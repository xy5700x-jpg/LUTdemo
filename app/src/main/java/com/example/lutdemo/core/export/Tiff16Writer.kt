package com.example.lutdemo.core.export

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 16bit RGB TIFF 写入器（基线 TIFF 6.0：未压缩、RGB、每通道 16bit、小端）。
 *
 * 不依赖任何库：手工拼 IFD，像素逐行写入（RGB 交错、每采样 2 字节小端），
 * 大图流式写盘不需要把整张 16bit 图像放进内存。
 *
 * 附带写入的标签：ImageWidth / ImageLength / BitsPerSample=16,16,16 / Compression=1 /
 * Photometric=RGB / SamplesPerPixel=3 / XResolution、YResolution=300dpi /
 * Software / DateTime / Orientation=1 / Make / Model（可选）。
 */
class Tiff16Writer(
    private val file: File,
    val width: Int,
    val height: Int,
    private val make: String? = null,
    private val model: String? = null,
    private val software: String = "LUTdemo 2.5",
    dateTime: String? = null
) : Closeable {

    private val out: BufferedOutputStream
    private val rowBuffer = ByteArray(width * 6)
    var rowsWritten = 0
        private set
    private var closed = false

    init {
        if (width <= 0 || height <= 0) throw IOException("TIFF 尺寸无效")
        file.parentFile?.mkdirs()
        val stream = BufferedOutputStream(FileOutputStream(file), 1 shl 16)
        try {
            val date = dateTime ?: SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())
            stream.write(buildHeader(date))
        } catch (t: Throwable) {
            stream.close()
            throw t
        }
        out = stream
    }

    /** 写入一行（三个数组长度都必须 ≥ [width]） */
    fun writeRow(r: ShortArray, g: ShortArray, b: ShortArray) {
        if (closed) throw IOException("TIFF 已关闭")
        if (rowsWritten >= height) throw IOException("写入行数超出图像高度")
        var p = 0
        val rb = rowBuffer
        for (x in 0 until width) {
            val rv = r[x].toInt() and 0xFFFF
            val gv = g[x].toInt() and 0xFFFF
            val bv = b[x].toInt() and 0xFFFF
            rb[p++] = (rv and 0xFF).toByte()
            rb[p++] = ((rv ushr 8) and 0xFF).toByte()
            rb[p++] = (gv and 0xFF).toByte()
            rb[p++] = ((gv ushr 8) and 0xFF).toByte()
            rb[p++] = (bv and 0xFF).toByte()
            rb[p++] = ((bv ushr 8) and 0xFF).toByte()
        }
        out.write(rb, 0, p)
        rowsWritten++
    }

    override fun close() {
        if (closed) return
        closed = true
        out.flush()
        out.close()
    }

    /** 一条 IFD 记录：inline 放不超过 4 字节的值，data 非空表示值放在 IFD 之后的附加区 */
    private class Entry(
        val tag: Int,
        val type: Int,
        val count: Int,
        val inline: ByteArray,
        val data: ByteArray?
    )

    /** 构建 TIFF 头 + IFD + 附加数据；像素数据紧跟其后（4 字节对齐） */
    private fun buildHeader(dateTime: String): ByteArray {
        val entries = ArrayList<Entry>()

        fun addShort(tag: Int, value: Int) {
            entries += Entry(tag, TYPE_SHORT, 1, pad4(shortBytes(value)), null)
        }

        fun addLong(tag: Int, value: Int) {
            entries += Entry(tag, TYPE_LONG, 1, longBytes(value), null)
        }

        fun addExtra(tag: Int, type: Int, count: Int, data: ByteArray) {
            if (data.size <= 4) {
                entries += Entry(tag, type, count, pad4(data), null)
            } else {
                entries += Entry(tag, type, count, ByteArray(4), data)
            }
        }

        fun addAscii(tag: Int, text: String) {
            if (text.isBlank()) return
            val bytes = (text + "\u0000").toByteArray(Charsets.US_ASCII)
            addExtra(tag, TYPE_ASCII, bytes.size, bytes)
        }

        // 按 tag 升序登记（TIFF 规范要求 IFD 按 tag 递增）
        addLong(256, width)
        addLong(257, height)
        addExtra(258, TYPE_SHORT, 3, shortBytes(16) + shortBytes(16) + shortBytes(16))
        addShort(259, 1)
        addShort(262, 2)
        addAscii(271, make.orEmpty())
        addAscii(272, model.orEmpty())
        addLong(273, 0) // StripOffsets 占位，稍后回填
        addShort(274, 1)
        addShort(277, 3)
        addLong(278, height)
        addLong(279, width * height * 6)
        addExtra(282, TYPE_RATIONAL, 1, longBytes(300) + longBytes(1))
        addExtra(283, TYPE_RATIONAL, 1, longBytes(300) + longBytes(1))
        addShort(284, 1)
        addShort(296, 2)
        addAscii(305, software)
        addAscii(306, dateTime)

        val sorted = entries.sortedBy { it.tag }
        val ifdOffset = 8
        val ifdSize = 2 + 12 * sorted.size + 4
        val extraStart = ifdOffset + ifdSize

        // 预分配附加数据偏移
        val extraOffsets = IntArray(sorted.size) { -1 }
        var cursor = extraStart
        sorted.forEachIndexed { index, entry ->
            val data = entry.data
            if (data != null) {
                extraOffsets[index] = cursor
                cursor += (data.size + 3) and 3.inv()
            }
        }
        val pixelOffset = (cursor + 3) and 3.inv()

        val buf = ByteArrayOutputStream(pixelOffset)
        buf.write(byteArrayOf('I'.code.toByte(), 'I'.code.toByte()))
        buf.write(shortBytes(42))
        buf.write(longBytes(ifdOffset))
        buf.write(shortBytes(sorted.size))
        sorted.forEachIndexed { index, entry ->
            buf.write(shortBytes(entry.tag))
            buf.write(shortBytes(entry.type))
            buf.write(longBytes(entry.count))
            when {
                entry.data != null -> buf.write(longBytes(extraOffsets[index]))
                entry.tag == 273 -> buf.write(longBytes(pixelOffset))
                else -> buf.write(entry.inline)
            }
        }
        buf.write(longBytes(0)) // 下一个 IFD = 无
        sorted.forEachIndexed { index, entry ->
            val data = entry.data ?: return@forEachIndexed
            buf.write(data)
            val pad = ((data.size + 3) and 3.inv()) - data.size
            repeat(pad) { buf.write(0) }
        }
        while (buf.size() < pixelOffset) buf.write(0)
        return buf.toByteArray()
    }

    private fun pad4(bytes: ByteArray): ByteArray =
        if (bytes.size >= 4) bytes.copyOf(4) else bytes.copyOf(4)

    private fun shortBytes(value: Int): ByteArray =
        byteArrayOf((value and 0xFF).toByte(), ((value ushr 8) and 0xFF).toByte())

    private fun longBytes(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )

    companion object {
        private const val TYPE_ASCII = 2
        private const val TYPE_SHORT = 3
        private const val TYPE_LONG = 4
        private const val TYPE_RATIONAL = 5
    }
}
