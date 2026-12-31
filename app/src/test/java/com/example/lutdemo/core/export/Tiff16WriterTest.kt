package com.example.lutdemo.core.export

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Tiff16WriterTest {

    private fun tempFile(): File =
        File.createTempFile("tiff16test", ".tiff").apply { deleteOnExit() }

    /** 从 TIFF 里按 tag 找 IFD 条目（类型 + 值），只用于测试解析 */
    private fun readEntry(bytes: ByteArray, tag: Int): Pair<Int, ByteArray>? {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val ifdOffset = buf.getInt(4)
        val count = buf.getShort(ifdOffset).toInt()
        for (i in 0 until count) {
            val pos = ifdOffset + 2 + i * 12
            val t = buf.getShort(pos).toInt()
            if (t != tag) continue
            val type = buf.getShort(pos + 2).toInt()
            val n = buf.getInt(pos + 4)
            val unit = when (type) {
                1, 2 -> 1
                3 -> 2
                4 -> 4
                else -> 1
            }
            val size = unit * n
            val data = if (size <= 4) {
                bytes.copyOfRange(pos + 8, pos + 8 + size)
            } else {
                val off = buf.getInt(pos + 8)
                bytes.copyOfRange(off, off + size)
            }
            return type to data
        }
        return null
    }

    @Test
    fun writesValidHeaderAndPixels() {
        val file = tempFile()
        val w = 3
        val h = 2
        val r = shortArrayOf(1000, 2000, 3000, 4000, 5000, 6000)
        val g = shortArrayOf(10, 20, 30, 40, 50, 60)
        val b = shortArrayOf(1, 2, 3, 4, 5, 6)
        Tiff16Writer(file, w, h, make = "SONY", model = "ILCE-7M4", dateTime = "2026:01:01 00:00:00").use { writer ->
            for (y in 0 until h) {
                writer.writeRow(
                    r.copyOfRange(y * w, y * w + w),
                    g.copyOfRange(y * w, y * w + w),
                    b.copyOfRange(y * w, y * w + w)
                )
            }
        }
        val bytes = file.readBytes()
        // 小端 II + 魔数 42
        assertEquals('I'.code, bytes[0].toInt())
        assertEquals('I'.code, bytes[1].toInt())
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(42, buf.getShort(2).toInt())

        // 尺寸
        val width = readEntry(bytes, 256)!!
        val height = readEntry(bytes, 257)!!
        assertEquals(w, ByteBuffer.wrap(width.second).order(ByteOrder.LITTLE_ENDIAN).getInt(0).let {
            if (width.first == 3) ByteBuffer.wrap(width.second).order(ByteOrder.LITTLE_ENDIAN).getShort(0).toInt()
            else ByteBuffer.wrap(width.second).order(ByteOrder.LITTLE_ENDIAN).getInt(0)
        })
        assertEquals(h, if (height.first == 3) {
            ByteBuffer.wrap(height.second).order(ByteOrder.LITTLE_ENDIAN).getShort(0).toInt()
        } else {
            ByteBuffer.wrap(height.second).order(ByteOrder.LITTLE_ENDIAN).getInt(0)
        })

        // 位深 16,16,16
        val bits = readEntry(bytes, 258)!!
        assertEquals(3, bits.second.size / 2)
        val bitsBuf = ByteBuffer.wrap(bits.second).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(16, bitsBuf.getShort(0).toInt())
        assertEquals(16, bitsBuf.getShort(2).toInt())
        assertEquals(16, bitsBuf.getShort(4).toInt())

        // Make / Model 字符串
        val make = String(readEntry(bytes, 271)!!.second, Charsets.US_ASCII).trim(' ')
        assertTrue("Make 应包含 SONY，实际 $make", make.startsWith("SONY"))

        // 像素数据：从 StripOffsets（tag 273）读取，逐点核对 RGB 小端 16bit
        val strip = readEntry(bytes, 273)!!
        val dataOffset = ByteBuffer.wrap(strip.second).order(ByteOrder.LITTLE_ENDIAN).getInt(0)
        for (i in 0 until w * h) {
            val base = dataOffset + i * 6
            assertEquals("R[$i]", r[i].toInt(), buf.getShort(base).toInt() and 0xFFFF)
            assertEquals("G[$i]", g[i].toInt(), buf.getShort(base + 2).toInt() and 0xFFFF)
            assertEquals("B[$i]", b[i].toInt(), buf.getShort(base + 4).toInt() and 0xFFFF)
        }
    }

    @Test
    fun maxValuesSurviveUnsigned() {
        // 16bit 无符号最大值 65535 必须原样写入（Short 负数）
        val file = tempFile()
        Tiff16Writer(file, 1, 1, dateTime = "2026:01:01 00:00:00").use { writer ->
            writer.writeRow(shortArrayOf(-1), shortArrayOf(-32768), shortArrayOf(0))
        }
        val bytes = file.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val strip = readEntry(bytes, 273)!!
        val off = ByteBuffer.wrap(strip.second).order(ByteOrder.LITTLE_ENDIAN).getInt(0)
        assertEquals(65535, buf.getShort(off).toInt() and 0xFFFF)
        assertEquals(32768, buf.getShort(off + 2).toInt() and 0xFFFF)
        assertEquals(0, buf.getShort(off + 4).toInt() and 0xFFFF)
    }
}
