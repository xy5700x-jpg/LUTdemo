package com.example.lutdemo.core.raw

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * RAW 容器解析（纯 Kotlin，无 Android 依赖，可直接在 JVM 单测里覆盖）。
 *
 * Android 系统没有开放 RAW 解拜耳 API，第三方解拜耳库又多是带 JNI 的大体积原生库。
 * 这里采用「读容器元数据 + 提取相机内嵌的最高质量 JPEG 预览」的通用方案：
 *
 * - **元数据**：解析 TIFF 系容器（DNG / CR2 / NEF / ARW / ORF / RW2 / PEF / SRW）的 IFD 标签，
 *   拿到机型、镜头、光圈、快门、ISO、焦距、拍摄时间、方向以及 RAW 画幅尺寸；
 * - **内嵌预览**：扫描整个文件里的 JPEG 流（SOI…EOI，用 SOF 段里的宽高比较像素数），
 *   挑选分辨率最高的一张。扫描法不依赖私有 IFD 结构，对 RAF / CR3 等非 TIFF 容器同样有效；
 * - 相机 / 手机写入的内嵌预览一般已完成去马赛克、白平衡与机内色彩处理，观感就是机内直出，
 *   且多数是全尺寸或半尺寸，足以用来调色与导出。
 *
 * 只接受 8bit 基线 / 扩展 / 渐进 JPEG（SOF0 / SOF1 / SOF2）：DNG 里 12bit 无损 JPEG 压缩的
 * 拜耳数据（SOF3）不是可显示的预览，直接跳过，避免把原始像素误当预览。
 */
object RawContainer {

    /** 支持的 RAW 类型（用于界面标注与日志） */
    enum class Kind(val label: String) {
        DNG("DNG"),
        ARW("ARW"),
        CR2("CR2"),
        CR3("CR3"),
        NEF("NEF"),
        RAF("RAF"),
        ORF("ORF"),
        RW2("RW2"),
        PEF("PEF"),
        SRW("SRW"),
        OTHER("RAW")
    }

    /** 从 RAW 容器里读到的拍摄元数据（缺省字段为 null，与 [com.example.lutdemo.core.ExifInfo] 对应） */
    data class Metadata(
        val make: String? = null,
        val model: String? = null,
        val lens: String? = null,
        val fNumber: Double? = null,
        val exposureTime: Double? = null,
        val iso: Int? = null,
        val focalLength: Double? = null,
        val dateTime: String? = null,
        /** TIFF 方向值（1..8），与 EXIF Orientation 一致 */
        val orientation: Int = 1,
        /** RAW 画幅宽（DNG 取 DefaultCropSize，其它取 CFA IFD 的原始宽高） */
        val rawWidth: Int? = null,
        val rawHeight: Int? = null,
        /** 是否带 DNGVersion 标签 */
        val isDng: Boolean = false
    )

    /**
     * 一段可用的内嵌 JPEG 预览。
     *
     * @param offset 在文件中的字节偏移
     * @param length 字节长度（含 SOI 与 EOI）
     * @param width  SOF 段记录的像素宽
     * @param height SOF 段记录的像素高
     */
    data class JpegSpan(
        val offset: Int,
        val length: Int,
        val width: Int,
        val height: Int
    ) {
        val pixelCount: Long get() = width.toLong() * height
    }

    private val EXTENSIONS: Map<String, Kind> = mapOf(
        "dng" to Kind.DNG,
        "arw" to Kind.ARW,
        "cr2" to Kind.CR2,
        "cr3" to Kind.CR3,
        "nef" to Kind.NEF,
        "nrw" to Kind.NEF,
        "raf" to Kind.RAF,
        "orf" to Kind.ORF,
        "rw2" to Kind.RW2,
        "pef" to Kind.PEF,
        "srw" to Kind.SRW,
        "raw" to Kind.OTHER,
        "rwl" to Kind.OTHER,
        "3fr" to Kind.OTHER,
        "erf" to Kind.OTHER,
        "kdc" to Kind.OTHER,
        "dcr" to Kind.OTHER,
        "mrw" to Kind.OTHER,
        "x3f" to Kind.OTHER,
        "iiq" to Kind.OTHER,
        "mos" to Kind.OTHER,
        "mef" to Kind.OTHER,
        "crw" to Kind.OTHER
    )

    private val MIME_KINDS: Map<String, Kind> = mapOf(
        "image/x-adobe-dng" to Kind.DNG,
        "image/x-sony-arw" to Kind.ARW,
        "image/arw" to Kind.ARW,
        "image/x-canon-cr2" to Kind.CR2,
        "image/x-canon-cr3" to Kind.CR3,
        "image/x-nikon-nef" to Kind.NEF,
        "image/x-fuji-raf" to Kind.RAF,
        "image/x-olympus-orf" to Kind.ORF,
        "image/x-panasonic-rw2" to Kind.RW2,
        "image/x-panasonic-raw2" to Kind.RW2,
        "image/x-pentax-pef" to Kind.PEF,
        "image/x-samsung-srw" to Kind.SRW,
        "image/x-dcraw" to Kind.OTHER
    )

    /** 按文件名后缀识别（不区分大小写）；未知返回 null */
    fun kindForName(fileName: String?): Kind? {
        val name = fileName?.trim().orEmpty()
        val dot = name.lastIndexOf('.')
        if (dot < 0 || dot == name.length - 1) return null
        return EXTENSIONS[name.substring(dot + 1).lowercase()]
    }

    /** 按 MIME 类型识别；未知返回 null */
    fun kindForMime(mimeType: String?): Kind? {
        val mime = mimeType?.trim()?.lowercase() ?: return null
        MIME_KINDS[mime]?.let { return it }
        // 有些提供方把 RAW 标成 image/x-xxx-raw / image/x-dcraw 的变体
        if (mime.startsWith("image/") && (mime.endsWith("-raw") || mime.contains("dng"))) {
            return Kind.OTHER
        }
        return null
    }

    /**
     * 综合文件名、MIME 与文件头魔数判断 RAW 类型。
     * 任何一个渠道能确定即返回；全都不像 RAW 时返回 null。
     */
    fun detectKind(fileName: String?, mimeType: String? = null, header: ByteArray? = null): Kind? {
        kindForName(fileName)?.let { return it }
        kindForMime(mimeType)?.let { return it }
        return kindForHeader(header)
    }

    /** 按文件头魔数识别容器类型 */
    fun kindForHeader(header: ByteArray?): Kind? {
        if (header == null || header.size < 8) return null
        // 富士 RAF: "FUJIFILMCCD-RAW "
        if (header[0] == 'F'.code.toByte() && header[1] == 'U'.code.toByte() &&
            header[2] == 'J'.code.toByte() && header[3] == 'I'.code.toByte()
        ) return Kind.RAF
        // 佳能 CR3: ISO BMFF，offset 4 为 "ftyp"，offset 8 为 "crx "
        if (header.size >= 12 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte() &&
            header[8] == 'c'.code.toByte() && header[9] == 'r'.code.toByte() &&
            header[10] == 'x'.code.toByte()
        ) return Kind.CR3

        val little = header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte()
        val big = header[0] == 'M'.code.toByte() && header[1] == 'M'.code.toByte()
        if (!little && !big) return null
        val b0 = header[2].toInt() and 0xFF
        val b1 = header[3].toInt() and 0xFF
        val magic = if (little) b0 or (b1 shl 8) else (b0 shl 8) or b1
        return when (magic) {
            42 -> Kind.DNG                 // 标准 TIFF 头（DNG / CR2 / NEF / ARW 等的共同基础）
            0x4F52, 0x5352 -> Kind.ORF     // IIRO / IIRS（奥林巴斯）
            0x55 -> Kind.RW2               // IIU\0（松下）
            else -> null
        }
    }

    /**
     * 解析 RAW 的拍摄元数据。
     *
     * - TIFF 系容器（DNG / CR2 / NEF / ARW / ORF / RW2 / PEF / SRW）：走 IFD 树；
     * - 佳能 CR3：解 ISO BMFF 里的 CMT1 / CMT2 两个内嵌 TIFF 块（分别是 IFD0 与 Exif IFD）；
     * - 富士 RAF：元数据不在 TIFF 里，返回空 [Metadata]，由上层从内嵌预览 JPEG 的 EXIF 补齐。
     */
    fun readMetadata(buffer: ByteBuffer, kind: Kind): Metadata {
        if (kind == Kind.RAF) return Metadata()
        if (kind == Kind.CR3) return readCr3Metadata(buffer)
        if (buffer.limit() < 8) return Metadata()
        val order = when {
            buffer.get(0) == 'I'.code.toByte() && buffer.get(1) == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
            buffer.get(0) == 'M'.code.toByte() && buffer.get(1) == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
            else -> return Metadata()
        }
        return TiffReader(buffer.duplicate().order(order)).read()
    }

    /**
     * 找出文件里所有可解码的 JPEG 预览，按像素数从大到小排序。
     * 同一个文件里的缩略图（如 EXIF 里的 160px 小图）通常包在外层 JPEG 的 APP1 段里，
     * 扫描器会整段跳过外层 JPEG，所以不会重复返回。
     */
    fun findJpegCandidates(buffer: ByteBuffer): List<JpegSpan> {
        val limit = buffer.limit()
        val result = ArrayList<JpegSpan>()
        val dup = buffer.duplicate()
        val chunkSize = 1 shl 18 // 256KB
        val chunk = ByteArray(chunkSize)
        val ff = 0xFF.toByte()
        val soi = 0xD8.toByte()
        var i = 0
        while (i + 3 < limit) {
            val n = minOf(chunkSize, limit - i)
            dup.position(i)
            dup.get(chunk, 0, n)
            val maxJ = n - 3
            var j = 0
            var next = -1
            while (j <= maxJ) {
                if (chunk[j] == ff && chunk[j + 1] == soi && chunk[j + 2] == ff) {
                    val span = probeJpeg(buffer, i + j)
                    if (span != null) {
                        result.add(span)
                        next = span.offset + span.length
                        break
                    }
                }
                j++
            }
            // 找到可用 JPEG 就跳过整段（避免把 JPEG 里的 EXIF 缩略图再找一遍）；
            // 没找到则前进整块（保留末尾 2 字节重叠，跨块边界的 SOI 不会漏）
            i = if (next >= 0) next else i + maxOf(1, n - 2)
        }
        result.sortWith(
            compareByDescending<JpegSpan> { it.pixelCount }.thenByDescending { it.length }
        )
        return result
    }

    /** 复制一段文件字节出来，用于解码预览或交给 EXIF 解析器 */
    fun copyBytes(buffer: ByteBuffer, offset: Int, length: Int): ByteArray {
        require(offset >= 0 && length >= 0 && offset + length <= buffer.limit()) {
            "范围越界: offset=$offset length=$length limit=${buffer.limit()}"
        }
        val out = ByteArray(length)
        val dup = buffer.duplicate()
        dup.position(offset)
        dup.get(out, 0, length)
        return out
    }

    /**
     * 从 `offset` 处的 SOI 开始，沿 JPEG 段结构一直走到 EOI。
     * 结构不合法（缺 SOF、段长度越界、提前截断、不支持的 SOF/精度）返回 null。
     */
    private fun probeJpeg(buffer: ByteBuffer, start: Int): JpegSpan? {
        val limit = buffer.limit()
        if (start + 4 > limit) return null
        if (u8(buffer, start) != 0xFF || u8(buffer, start + 1) != 0xD8) return null
        var pos = start + 2
        var width = 0
        var height = 0
        var sawSof = false
        while (pos < limit) {
            if (u8(buffer, pos) != 0xFF) return null
            while (pos < limit && u8(buffer, pos) == 0xFF) pos++
            if (pos >= limit) return null
            val marker = u8(buffer, pos)
            pos++
            when {
                marker == 0xD9 -> {
                    return if (sawSof) JpegSpan(start, pos - start, width, height) else null
                }
                marker == 0xD8 -> return null          // 还没结束就遇到下一个 SOI，视为无效
                marker == 0x00 -> return null          // 段外出现填充字节
                marker == 0x01 || marker in 0xD0..0xD7 -> Unit // 无长度的独立标记
                else -> {
                    if (pos + 2 > limit) return null
                    val len = u16(buffer, pos)
                    if (len < 2 || pos + len > limit) return null
                    val isSof = marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC
                    if (isSof) {
                        // 只接受 8bit 的基线 / 扩展 / 渐进帧；无损（C3/C7）、算术编码等直接拒绝
                        if (marker != 0xC0 && marker != 0xC1 && marker != 0xC2) return null
                        if (len < 7) return null
                        if (u8(buffer, pos + 2) != 8) return null
                        height = u16(buffer, pos + 3)
                        width = u16(buffer, pos + 5)
                        if (width <= 0 || height <= 0) return null
                        sawSof = true
                    }
                    pos += len
                    if (marker == 0xDA) {
                        // 跳过熵编码数据，直到下一个真正的标记（跳过 FF00 填充与 RST）
                        while (true) {
                            if (pos + 1 >= limit) return null
                            if (u8(buffer, pos) == 0xFF) {
                                val next = u8(buffer, pos + 1)
                                when {
                                    next == 0x00 -> pos += 2
                                    next == 0xFF -> pos += 1
                                    next in 0xD0..0xD7 -> pos += 2
                                    else -> break
                                }
                            } else {
                                pos++
                            }
                        }
                    }
                }
            }
        }
        return null
    }

    private fun u8(buffer: ByteBuffer, pos: Int): Int = buffer.get(pos).toInt() and 0xFF

    /** JPEG 段长度固定大端 */
    private fun u16(buffer: ByteBuffer, pos: Int): Int =
        ((buffer.get(pos).toInt() and 0xFF) shl 8) or (buffer.get(pos + 1).toInt() and 0xFF)

    // ------------------------------------------------------------------ CR3（ISO BMFF）

    /**
     * CR3 的拍摄参数在 moov 下 uuid 里的 CMT1 / CMT2 块中，每块内容都是一个完整的小 TIFF：
     * CMT1 是 IFD0（厂商 / 机型 / 方向 / 时间），CMT2 是 Exif IFD（光圈 / 快门 / ISO / 镜头 / 焦距）。
     */
    private fun readCr3Metadata(buffer: ByteBuffer): Metadata {
        val cmt1 = findCr3TiffBox(buffer, "CMT1".toByteArray(Charsets.US_ASCII)) ?: return Metadata()
        val cmt2 = findCr3TiffBox(buffer, "CMT2".toByteArray(Charsets.US_ASCII))
        val rootOrder = tiffOrder(cmt1) ?: return Metadata()
        val root = TiffReader(ByteBuffer.wrap(cmt1).order(rootOrder)).read()
        val exif = cmt2?.let { blob ->
            val order = tiffOrder(blob) ?: rootOrder
            TiffReader(ByteBuffer.wrap(blob).order(order), rootAsExif = true).read()
        }
        return Metadata(
            make = root.make ?: exif?.make,
            model = root.model ?: exif?.model,
            lens = root.lens ?: exif?.lens,
            fNumber = root.fNumber ?: exif?.fNumber,
            exposureTime = root.exposureTime ?: exif?.exposureTime,
            iso = root.iso ?: exif?.iso,
            focalLength = root.focalLength ?: exif?.focalLength,
            dateTime = root.dateTime ?: exif?.dateTime,
            orientation = if (root.orientation != 1) root.orientation else (exif?.orientation ?: 1),
            // CMT1 里的宽高是预览图尺寸而不是传感器画幅，这里不输出
            rawWidth = null,
            rawHeight = null,
            isDng = false
        )
    }

    /** 在文件前部寻找 "CMT1" / "CMT2" 盒子，且盒子负载以 TIFF 头开始；返回 TIFF 字节 */
    private fun findCr3TiffBox(buffer: ByteBuffer, tag: ByteArray, maxScan: Int = 8 * 1024 * 1024): ByteArray? {
        val limit = minOf(buffer.limit(), maxScan)
        val chunkSize = 1 shl 16
        val chunk = ByteArray(chunkSize)
        val dup = buffer.duplicate()
        var i = 0
        while (i + 12 <= limit) {
            val n = minOf(chunkSize, limit - i)
            dup.position(i)
            dup.get(chunk, 0, n)
            val maxJ = n - 12
            for (j in 0..maxJ) {
                if (chunk[j] != tag[0] || chunk[j + 1] != tag[1] ||
                    chunk[j + 2] != tag[2] || chunk[j + 3] != tag[3]
                ) continue
                val g = i + j
                if (g < 4) continue
                val b0 = chunk[j + 4]
                val b1 = chunk[j + 5]
                val b6 = chunk[j + 6]
                val b7 = chunk[j + 7]
                val tiffHeader = (b0 == 'I'.code.toByte() && b1 == 'I'.code.toByte() && b6 == 42.toByte()) ||
                    (b0 == 'M'.code.toByte() && b1 == 'M'.code.toByte() && b6 == 0.toByte() && b7 == 42.toByte())
                if (!tiffHeader) continue
                // 盒子结构：[size:4][type:4][payload]，size 为大端
                val size = ((u8(buffer, g - 4) shl 24) or (u8(buffer, g - 3) shl 16) or
                    (u8(buffer, g - 2) shl 8) or u8(buffer, g - 1)).toLong() and 0xFFFFFFFFL
                val end = g - 4 + size
                if (size >= 12 && end <= buffer.limit()) {
                    val length = (size - 8).toInt()
                    return copyBytes(buffer, g + 4, length)
                }
            }
            i += maxOf(1, n - 11)
        }
        return null
    }

    private fun tiffOrder(blob: ByteArray): ByteOrder? {
        if (blob.size < 8) return null
        return when {
            blob[0] == 'I'.code.toByte() && blob[1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
            blob[0] == 'M'.code.toByte() && blob[1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
            else -> null
        }
    }

    // ------------------------------------------------------------------ TIFF / EXIF

    /**
     * 轻量 TIFF IFD 读取器：只读本 App 需要的标签，不追求完整 TIFF 实现。
     *
     * @param rootAsExif 为 true 时把根 IFD 当作 Exif IFD 解析（CR3 的 CMT2 就是这种结构）
     */
    private class TiffReader(
        private val buf: ByteBuffer,
        private val rootAsExif: Boolean = false
    ) {
        private val limit = buf.limit()
        private val visited = HashSet<Int>()
        private val queue = ArrayDeque<IfdRef>()

        private data class IfdRef(val offset: Int, val exif: Boolean)

        private var make: String? = null
        private var model: String? = null
        private var lens: String? = null
        private var fNumber: Double? = null
        private var exposureTime: Double? = null
        private var iso: Int? = null
        private var focalLength: Double? = null
        private var dateTimeOriginal: String? = null
        private var dateTimeDigitized: String? = null
        private var dateTimeIfd0: String? = null
        private var orientation: Int = 1
        private var isDng = false

        private var cropWidth: Int = 0
        private var cropHeight: Int = 0
        private var cfaWidth: Int = 0
        private var cfaHeight: Int = 0
        private var cfaArea: Long = 0
        private var maxWidth: Int = 0
        private var maxHeight: Int = 0
        private var maxArea: Long = 0

        private data class Entry(
            val tag: Int,
            val type: Int,
            val count: Int,
            val valuePos: Int
        )

        fun read(): Metadata {
            if (limit < 8) return Metadata()
            val ifd0 = u32(4)
            if (ifd0 <= 0 || ifd0 >= limit) return Metadata()
            queue.add(IfdRef(ifd0.toInt(), exif = rootAsExif))
            while (queue.isNotEmpty() && visited.size < 64) {
                val ref = queue.removeFirst()
                parseIfd(ref)
            }
            val sensorW: Int?
            val sensorH: Int?
            when {
                cropWidth > 0 && cropHeight > 0 -> {
                    sensorW = cropWidth
                    sensorH = cropHeight
                }
                cfaWidth > 0 && cfaHeight > 0 -> {
                    sensorW = cfaWidth
                    sensorH = cfaHeight
                }
                maxWidth > 0 && maxHeight > 0 -> {
                    sensorW = maxWidth
                    sensorH = maxHeight
                }
                else -> {
                    sensorW = null
                    sensorH = null
                }
            }
            return Metadata(
                make = make,
                model = model,
                lens = lens,
                fNumber = fNumber,
                exposureTime = exposureTime,
                iso = iso,
                focalLength = focalLength,
                dateTime = dateTimeOriginal ?: dateTimeDigitized ?: dateTimeIfd0,
                orientation = orientation,
                rawWidth = sensorW,
                rawHeight = sensorH,
                isDng = isDng
            )
        }

        private fun parseIfd(ref: IfdRef) {
            val offset = ref.offset
            if (offset <= 0 || offset + 2 > limit || !visited.add(offset)) return
            val count = u16(offset)
            if (count <= 0 || count > 4096) return
            var p = offset + 2
            val entries = ArrayList<Entry>(count)
            for (i in 0 until count) {
                if (p + 12 > limit) break
                val tag = u16(p)
                val type = u16(p + 2)
                val n = u32(p + 4)
                val size = typeSize(type)
                if (size > 0 && n > 0 && n <= 0x7FFFFFFFL) {
                    val total = n * size
                    if (total <= limit) {
                        val valuePos: Int = if (total <= 4) {
                            p + 8
                        } else {
                            val off = u32(p + 8)
                            if (off > 0 && off < limit) off.toInt() else -1
                        }
                        if (valuePos >= 0) {
                            entries.add(Entry(tag, type, n.toInt(), valuePos))
                        }
                    }
                }
                p += 12
            }
            // 下一个 IFD（同一链上的缩略图 / 子图）
            if (p + 4 <= limit) {
                val next = u32(p)
                if (next > 0 && next < limit && next <= Int.MAX_VALUE) {
                    queue.add(IfdRef(next.toInt(), exif = ref.exif))
                }
            }
            processEntries(entries, ref.exif)
        }

        private fun processEntries(entries: List<Entry>, isExifIfd: Boolean) {
            // 先判断这个 IFD 是什么类型的图像，再收集标签
            var width = 0
            var height = 0
            var photometric = -1
            for (e in entries) {
                if (isExifIfd) {
                    when (e.tag) {
                        0x829A -> exposureTime = rational(e, 0)?.takeIf { it > 0.0 } ?: exposureTime
                        0x829D -> fNumber = rational(e, 0)?.takeIf { it > 0.0 } ?: fNumber
                        0x8827 -> iso = intAt(e, 0).takeIf { it > 0 } ?: iso
                        0x9003 -> dateTimeOriginal = ascii(e) ?: dateTimeOriginal
                        0x9004 -> dateTimeDigitized = ascii(e) ?: dateTimeDigitized
                        0x920A -> focalLength = rational(e, 0)?.takeIf { it > 0.0 } ?: focalLength
                        0xA434 -> lens = ascii(e) ?: lens
                    }
                    continue
                }
                when (e.tag) {
                    0x8769 -> numberAt(e, 0)?.let { ptr ->
                        if (ptr > 0 && ptr < limit) queue.add(IfdRef(ptr.toInt(), exif = true))
                    }
                    0x014A -> for (i in 0 until e.count) {
                        numberAt(e, i)?.let { ptr ->
                            if (ptr > 0 && ptr < limit) queue.add(IfdRef(ptr.toInt(), exif = false))
                        }
                    }
                    0x010F -> make = ascii(e) ?: make
                    0x0110 -> model = ascii(e) ?: model
                    0x0112 -> {
                        val v = intAt(e, 0)
                        if (v in 1..8) orientation = v
                    }
                    0x0132 -> dateTimeIfd0 = ascii(e) ?: dateTimeIfd0
                    0x0100 -> width = intAt(e, 0)
                    0x0101 -> height = intAt(e, 0)
                    0x0106 -> photometric = intAt(e, 0)
                    0xC612 -> isDng = true
                    0xC620 -> {
                        // DefaultCropSize: 长边可能带内边距，按 DNG 规范取有效画幅
                        val w = numberAt(e, 0)
                        val h = numberAt(e, 1)
                        if (w != null && h != null && w > 0 && h > 0) {
                            cropWidth = w.toInt()
                            cropHeight = h.toInt()
                        }
                    }
                }
            }
            if (isExifIfd) return
            if (width > 0 && height > 0) {
                val area = width.toLong() * height
                // 优先记住 CFA（拜耳原始数据）那个 IFD 的尺寸
                if (photometric == 32803) {
                    if (area > cfaArea) {
                        cfaArea = area
                        cfaWidth = width
                        cfaHeight = height
                    }
                } else if (area > maxArea) {
                    maxArea = area
                    maxWidth = width
                    maxHeight = height
                }
            }
        }

        private fun typeSize(type: Int): Int = when (type) {
            1, 2, 6, 7 -> 1
            3, 8 -> 2
            4, 9, 11, 13 -> 4
            5, 10, 12 -> 8
            else -> 0
        }

        private fun ascii(e: Entry): String? {
            if (e.type != 2 || e.count <= 0) return null
            val len = minOf(e.count, limit - e.valuePos)
            if (len <= 0) return null
            val bytes = ByteArray(len)
            val dup = buf.duplicate()
            dup.position(e.valuePos)
            dup.get(bytes, 0, len)
            var end = 0
            while (end < bytes.size && bytes[end].toInt() != 0) end++
            return String(bytes, 0, end, Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
        }

        /** 读取第 index 个元素为 Long（SHORT / LONG / BYTE 等整数类型） */
        private fun numberAt(e: Entry, index: Int): Long? {
            if (index < 0 || index >= e.count) return null
            return when (e.type) {
                1, 7 -> {
                    val p = e.valuePos + index
                    if (p >= limit) null else (buf.get(p).toLong() and 0xFF)
                }
                3 -> {
                    val p = e.valuePos + index * 2
                    if (p + 2 > limit) null else u16(p).toLong()
                }
                4, 13 -> {
                    val p = e.valuePos + index * 4
                    if (p + 4 > limit) null else u32(p)
                }
                6 -> {
                    val p = e.valuePos + index
                    if (p >= limit) null else buf.get(p).toLong()
                }
                8 -> {
                    val p = e.valuePos + index * 2
                    if (p + 2 > limit) null else u16(p).toShort().toLong()
                }
                9 -> {
                    val p = e.valuePos + index * 4
                    if (p + 4 > limit) null else u32(p).toInt().toLong()
                }
                else -> null
            }
        }

        private fun intAt(e: Entry, index: Int): Int = numberAt(e, index)?.toInt() ?: 0

        /** 读取第 index 个 RATIONAL / SRATIONAL（也兼容整数类型），除数为 0 时返回 null */
        private fun rational(e: Entry, index: Int): Double? {
            if (index < 0 || index >= e.count) return null
            return when (e.type) {
                5 -> {
                    val p = e.valuePos + index * 8
                    if (p + 8 > limit) return null
                    val num = u32(p).toDouble()
                    val den = u32(p + 4).toDouble()
                    if (den == 0.0) null else num / den
                }
                10 -> {
                    val p = e.valuePos + index * 8
                    if (p + 8 > limit) return null
                    val num = u32(p).toInt().toDouble()
                    val den = u32(p + 4).toInt().toDouble()
                    if (den == 0.0) null else num / den
                }
                else -> numberAt(e, index)?.toDouble()
            }
        }

        private fun u16(pos: Int): Int =
            buf.getShort(pos).toInt() and 0xFFFF

        private fun u32(pos: Int): Long =
            buf.getInt(pos).toLong() and 0xFFFFFFFFL
    }
}
