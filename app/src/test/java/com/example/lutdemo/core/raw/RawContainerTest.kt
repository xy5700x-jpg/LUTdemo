package com.example.lutdemo.core.raw

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * [RawContainer] 的纯 JVM 测试：用合成的 TIFF / DNG 与 ImageIO 生成的 JPEG 覆盖
 * 容器识别、IFD / EXIF 解析、内嵌预览挑选与各种异常场景。
 */
class RawContainerTest {

    @Test
    fun detectsKindsByExtension() {
        assertEquals(RawContainer.Kind.DNG, RawContainer.kindForName("IMG_0001.DNG"))
        assertEquals(RawContainer.Kind.ARW, RawContainer.kindForName("DSC01234.ARW"))
        assertEquals(RawContainer.Kind.CR2, RawContainer.kindForName("IMG_1234.CR2"))
        assertEquals(RawContainer.Kind.CR3, RawContainer.kindForName("IMG_1234.CR3"))
        assertEquals(RawContainer.Kind.NEF, RawContainer.kindForName("DSC_0001.nef"))
        assertEquals(RawContainer.Kind.NEF, RawContainer.kindForName("DSC_0001.NRW"))
        assertEquals(RawContainer.Kind.RAF, RawContainer.kindForName("DSCF0001.RAF"))
        assertEquals(RawContainer.Kind.ORF, RawContainer.kindForName("P1010001.ORF"))
        assertEquals(RawContainer.Kind.RW2, RawContainer.kindForName("P1000001.RW2"))
        assertEquals(RawContainer.Kind.PEF, RawContainer.kindForName("IMGP0001.PEF"))
        assertEquals(RawContainer.Kind.SRW, RawContainer.kindForName("SAM0001.SRW"))
        assertEquals(RawContainer.Kind.OTHER, RawContainer.kindForName("photo.3fr"))

        assertNull(RawContainer.kindForName("photo.jpg"))
        assertNull(RawContainer.kindForName("photo.png"))
        assertNull(RawContainer.kindForName("no_extension"))
        assertNull(RawContainer.kindForName("trailing."))
        assertNull(RawContainer.kindForName(null))
    }

    @Test
    fun detectsKindsByMime() {
        assertEquals(RawContainer.Kind.DNG, RawContainer.kindForMime("image/x-adobe-dng"))
        assertEquals(RawContainer.Kind.ARW, RawContainer.kindForMime("image/x-sony-arw"))
        assertEquals(RawContainer.Kind.CR2, RawContainer.kindForMime("image/x-canon-cr2"))
        assertEquals(RawContainer.Kind.NEF, RawContainer.kindForMime("image/x-nikon-nef"))
        assertEquals(RawContainer.Kind.RAF, RawContainer.kindForMime("image/x-fuji-raf"))
        assertEquals(RawContainer.Kind.OTHER, RawContainer.kindForMime("image/x-dcraw"))
        assertEquals(RawContainer.Kind.OTHER, RawContainer.kindForMime("image/x-custom-raw"))
        assertNull(RawContainer.kindForMime("image/jpeg"))
        assertNull(RawContainer.kindForMime("application/octet-stream"))
        assertNull(RawContainer.kindForMime(null))
    }

    @Test
    fun detectsKindsByHeaderMagic() {
        // 标准 TIFF 头（DNG / 没有扩展名时兜底识别）
        assertEquals(
            RawContainer.Kind.DNG,
            RawContainer.kindForHeader(byteArrayOf(0x49, 0x49, 0x2A, 0x00, 8, 0, 0, 0))
        )
        // 富士 RAF
        assertEquals(
            RawContainer.Kind.RAF,
            RawContainer.kindForHeader("FUJIFILMCCD-RAW ".toByteArray() + ByteArray(8))
        )
        // 佳能 CR3：ISO BMFF，ftyp + crx
        assertEquals(
            RawContainer.Kind.CR3,
            RawContainer.kindForHeader(
                byteArrayOf(0x00, 0x00, 0x00, 0x20) +
                    "ftypcrx ".toByteArray() + ByteArray(8)
            )
        )
        // 奥林巴斯 ORF 的 "IIRO"
        assertEquals(
            RawContainer.Kind.ORF,
            RawContainer.kindForHeader(byteArrayOf(0x49, 0x49, 0x52, 0x4F, 8, 0, 0, 0))
        )
        // 松下 RW2 的 "IIU\0"
        assertEquals(
            RawContainer.Kind.RW2,
            RawContainer.kindForHeader(byteArrayOf(0x49, 0x49, 0x55, 0x00, 8, 0, 0, 0))
        )
        // 普通 JPEG / 太短 / null
        assertNull(RawContainer.kindForHeader(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0x10, 0x4A, 0x46)))
        assertNull(RawContainer.kindForHeader(byteArrayOf(1, 2, 3)))
        assertNull(RawContainer.kindForHeader(null))
    }

    @Test
    fun detectKindPrefersNameThenMimeThenHeader() {
        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0x10, 0x4A, 0x46)
        // 文件名是 .arw 时，即使文件头是别的内容也按 ARW 处理（后续解析失败会返回 null）
        assertEquals(
            RawContainer.Kind.ARW,
            RawContainer.detectKind("A.ARW", "image/jpeg", jpegHeader)
        )
        // 没有后缀时看 MIME
        assertEquals(
            RawContainer.Kind.DNG,
            RawContainer.detectKind(null, "image/x-adobe-dng", jpegHeader)
        )
        // 两者都没有时看魔数
        assertEquals(
            RawContainer.Kind.DNG,
            RawContainer.detectKind("blob", "application/octet-stream", byteArrayOf(0x49, 0x49, 0x2A, 0x00, 8, 0, 0, 0))
        )
        assertNull(RawContainer.detectKind("photo.jpg", "image/jpeg", jpegHeader))
    }

    @Test
    fun readsTiffAndExifMetadata() {
        val ifd0 = listOf(
            asciiSpec(0x010F, "SONY"),
            asciiSpec(0x0110, "ILCE-7CM2"),
            shortSpec(0x0112, 6),
            shortSpec(0x0100, 6000),
            shortSpec(0x0101, 4000),
            shortSpec(0x0106, 32803),
            shortSpec(0x0103, 7),
            bytesSpec(0xC612, byteArrayOf(1, 4, 0, 0)),
            longSpec(0xC620, 6000L, 4000L)
        )
        val exif = listOf(
            rationalSpec(0x829D, 18L to 10L),
            rationalSpec(0x829A, 1L to 250L),
            shortSpec(0x8827, 400),
            rationalSpec(0x920A, 35L to 1L),
            asciiSpec(0x9003, "2025:05:01 12:30:00"),
            asciiSpec(0xA434, "FE 35mm F1.4 GM")
        )
        val bytes = buildTiff(ifd0, exif, trailing = jpegBytes(64, 48), little = true)
        val meta = RawContainer.readMetadata(ByteBuffer.wrap(bytes), RawContainer.Kind.DNG)

        assertEquals("SONY", meta.make)
        assertEquals("ILCE-7CM2", meta.model)
        assertEquals("FE 35mm F1.4 GM", meta.lens)
        assertEquals(1.8, meta.fNumber!!, 1e-9)
        assertEquals(1.0 / 250.0, meta.exposureTime!!, 1e-12)
        assertEquals(400, meta.iso)
        assertEquals(35.0, meta.focalLength!!, 1e-9)
        assertEquals("2025:05:01 12:30:00", meta.dateTime)
        assertEquals(6, meta.orientation)
        assertEquals(6000, meta.rawWidth)
        assertEquals(4000, meta.rawHeight)
        assertTrue(meta.isDng)
    }

    @Test
    fun readsBigEndianTiffMetadata() {
        val ifd0 = listOf(
            asciiSpec(0x010F, "NIKON CORPORATION"),
            asciiSpec(0x0110, "NIKON Z f2"),
            shortSpec(0x0112, 1),
            shortSpec(0x0100, 6048),
            shortSpec(0x0101, 4032),
            shortSpec(0x0106, 32803)
        )
        val exif = listOf(
            rationalSpec(0x829D, 28L to 10L),
            rationalSpec(0x829A, 1L to 100L),
            shortSpec(0x8827, 100),
            asciiSpec(0x9003, "2024:11:02 08:15:30")
        )
        val bytes = buildTiff(ifd0, exif, trailing = ByteArray(0), little = false)
        // 大端头 "MM\0*"，确认魔数识别也认
        assertEquals(RawContainer.Kind.DNG, RawContainer.kindForHeader(bytes))

        val meta = RawContainer.readMetadata(ByteBuffer.wrap(bytes), RawContainer.Kind.NEF)
        assertEquals("NIKON CORPORATION", meta.make)
        assertEquals("NIKON Z f2", meta.model)
        assertEquals(2.8, meta.fNumber!!, 1e-9)
        assertEquals(1.0 / 100.0, meta.exposureTime!!, 1e-12)
        assertEquals(100, meta.iso)
        assertEquals("2024:11:02 08:15:30", meta.dateTime)
        assertEquals(6048, meta.rawWidth)
        assertEquals(4032, meta.rawHeight)
        assertFalse(meta.isDng)
    }

    @Test
    fun metadataFallsBackToCfaDimensionsThenLargestIfd() {
        // 没有 DefaultCropSize 时用 CFA IFD 的宽高
        val cfaOnly = buildTiff(
            listOf(
                asciiSpec(0x010F, "FUJIFILM"),
                shortSpec(0x0100, 7728),
                shortSpec(0x0101, 5152),
                shortSpec(0x0106, 32803)
            ),
            emptyList(),
            trailing = ByteArray(0)
        )
        val meta = RawContainer.readMetadata(ByteBuffer.wrap(cfaOnly), RawContainer.Kind.ARW)
        assertEquals(7728, meta.rawWidth)
        assertEquals(5152, meta.rawHeight)
        assertFalse(meta.isDng)

        // 既没有 DefaultCropSize 也没有 CFA（例如只有缩略图 IFD）时，用最大 IFD 尺寸兜底
        val plain = buildTiff(
            listOf(
                shortSpec(0x0100, 1616),
                shortSpec(0x0101, 1080),
                shortSpec(0x0106, 2)
            ),
            emptyList(),
            trailing = ByteArray(0)
        )
        val fallback = RawContainer.readMetadata(ByteBuffer.wrap(plain), RawContainer.Kind.ARW)
        assertEquals(1616, fallback.rawWidth)
        assertEquals(1080, fallback.rawHeight)
    }

    @Test
    fun metadataDefaultsAreSafeOnGarbage() {
        val empty = RawContainer.readMetadata(ByteBuffer.wrap(ByteArray(0)), RawContainer.Kind.DNG)
        assertEquals(1, empty.orientation)
        assertNull(empty.make)
        assertNull(empty.rawWidth)

        // 声称是 TIFF 但 IFD 偏移越界：不应抛异常
        val broken = ByteArray(64)
        broken[0] = 'I'.code.toByte()
        broken[1] = 'I'.code.toByte()
        broken[2] = 42.toByte()
        broken[4] = 0xFF.toByte()
        broken[5] = 0xFF.toByte()
        broken[6] = 0xFF.toByte()
        broken[7] = 0x7F
        val meta = RawContainer.readMetadata(ByteBuffer.wrap(broken), RawContainer.Kind.DNG)
        assertEquals(1, meta.orientation)
        assertNull(meta.rawWidth)

        // RAF / CR3 的元数据交给内嵌 JPEG EXIF 补齐，这里直接返回空
        val raf = RawContainer.readMetadata(ByteBuffer.wrap(byteArrayOf(1, 2, 3, 4)), RawContainer.Kind.RAF)
        assertNull(raf.make)
    }

    @Test
    fun readsCr3MetadataFromCmtBoxesAndFindsPreview() {
        val cmt1 = buildTiff(
            listOf(
                asciiSpec(0x010F, "Canon"),
                asciiSpec(0x0110, "Canon EOS R6 Mark II"),
                shortSpec(0x0112, 1),
                shortSpec(0x0100, 3408),
                shortSpec(0x0101, 2272),
                asciiSpec(0x0132, "2021:05:12 12:21:21")
            ),
            emptyList(),
            ByteArray(0)
        )
        val cmt2 = buildTiff(
            listOf(
                rationalSpec(0x829D, 28L to 10L),
                rationalSpec(0x829A, 1L to 200L),
                shortSpec(0x8827, 100),
                rationalSpec(0x920A, 135L to 1L),
                asciiSpec(0x9003, "2021:05:12 12:21:21"),
                asciiSpec(0xA434, "RF70-200mm F2.8 L IS USM")
            ),
            emptyList(),
            ByteArray(0)
        )
        val preview = jpegBytes(1620, 1080)
        // ftyp 头（让 kindForHeader 认识）+ moov 里的 CMT1 / CMT2 + 预览 JPEG
        val file = box("ftyp", "crx ".toByteArray() + ByteArray(8)) +
            box("moov", box("CMT1", cmt1) + box("CMT2", cmt2)) +
            preview

        assertEquals(RawContainer.Kind.CR3, RawContainer.kindForHeader(file))
        val spans = RawContainer.findJpegCandidates(ByteBuffer.wrap(file))
        assertEquals(1, spans.size)
        assertEquals(1620, spans[0].width)
        assertEquals(1080, spans[0].height)
        assertArrayEquals(preview, RawContainer.copyBytes(ByteBuffer.wrap(file), spans[0].offset, spans[0].length))

        val meta = RawContainer.readMetadata(ByteBuffer.wrap(file), RawContainer.Kind.CR3)
        assertEquals("Canon", meta.make)
        assertEquals("Canon EOS R6 Mark II", meta.model)
        assertEquals("RF70-200mm F2.8 L IS USM", meta.lens)
        assertEquals(2.8, meta.fNumber!!, 1e-9)
        assertEquals(1.0 / 200.0, meta.exposureTime!!, 1e-12)
        assertEquals(100, meta.iso)
        assertEquals(135.0, meta.focalLength!!, 1e-9)
        assertEquals("2021:05:12 12:21:21", meta.dateTime)
        // CMT1 里的 3408×2272 是预览尺寸，不应被当成 RAW 画幅
        assertNull(meta.rawWidth)
        assertNull(meta.rawHeight)
    }

    @Test
    fun findsLargestEmbeddedJpegAndExtractsExactBytes() {
        val small = jpegBytes(160, 120)
        val medium = jpegBytes(320, 240)
        val large = jpegBytes(640, 480)
        val bytes = buildTiff(
            listOf(asciiSpec(0x010F, "SONY")),
            emptyList(),
            trailing = small + ByteArray(16) + large + ByteArray(7) + medium
        )
        val buffer = ByteBuffer.wrap(bytes)
        val spans = RawContainer.findJpegCandidates(buffer)

        assertEquals(3, spans.size)
        assertEquals(640, spans[0].width)
        assertEquals(480, spans[0].height)
        assertEquals(320, spans[1].width)
        assertEquals(160, spans[2].width)

        val extracted = RawContainer.copyBytes(buffer, spans[0].offset, spans[0].length)
        assertArrayEquals(large, extracted)

        val second = RawContainer.copyBytes(buffer, spans[1].offset, spans[1].length)
        assertArrayEquals(medium, second)
        // 排在第二的 medium 位于文件最末尾，结束位置应正好等于文件长度
        val third = RawContainer.copyBytes(buffer, spans[2].offset, spans[2].length)
        assertArrayEquals(small, third)
        assertEquals(buffer.limit(), spans[1].offset + spans[1].length)
    }

    @Test
    fun skipsThumbnailStoredInsideExifSegment() {
        val big = jpegBytes(640, 480)
        val thumb = jpegBytes(64, 48)
        // 在 SOI 之后插入一个 APP1 段，里面塞进 EXIF 缩略图
        val payload = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII) + thumb
        val len = payload.size + 2
        val segment = byteArrayOf(
            0xFF.toByte(), 0xE1.toByte(),
            ((len shr 8) and 0xFF).toByte(), (len and 0xFF).toByte()
        ) + payload
        val withThumb = big.copyOfRange(0, 2) + segment + big.copyOfRange(2, big.size)

        val bytes = buildTiff(emptyList(), emptyList(), trailing = withThumb)
        val spans = RawContainer.findJpegCandidates(ByteBuffer.wrap(bytes))
        assertEquals(1, spans.size)
        assertEquals(640, spans[0].width)
        assertArrayEquals(withThumb, RawContainer.copyBytes(ByteBuffer.wrap(bytes), spans[0].offset, spans[0].length))
    }

    @Test
    fun ignoresLosslessAndTruncatedJpegData() {
        val lossless = buildFakeJpeg(sofMarker = 0xC3, width = 4000, height = 3000, precision = 16)
        val valid = jpegBytes(320, 240)
        val truncated = valid.copyOf(valid.size / 2)

        val bytes = buildTiff(emptyList(), emptyList(), trailing = lossless + valid + truncated)
        val spans = RawContainer.findJpegCandidates(ByteBuffer.wrap(bytes))
        assertEquals(1, spans.size)
        assertEquals(320, spans[0].width)
        assertArrayEquals(valid, RawContainer.copyBytes(ByteBuffer.wrap(bytes), spans[0].offset, spans[0].length))

        // 只有截断的 JPEG：找不到任何候选
        assertTrue(RawContainer.findJpegCandidates(ByteBuffer.wrap(truncated)).isEmpty())
        // 只有无损 JPEG：同样没有候选
        assertTrue(RawContainer.findJpegCandidates(ByteBuffer.wrap(lossless)).isEmpty())
    }

    @Test
    fun scansAcrossChunkBoundaries() {
        // 把 JPEG 放在 256KB 分块边界上，验证分块扫描不会漏掉跨块的 SOI
        val jpeg = jpegBytes(64, 48)
        val prefix = ByteArray(256 * 1024 - 1) { 0x11 }
        val data = prefix + jpeg
        val spans = RawContainer.findJpegCandidates(ByteBuffer.wrap(data))
        assertEquals(1, spans.size)
        assertEquals(prefix.size, spans[0].offset)
        assertArrayEquals(jpeg, RawContainer.copyBytes(ByteBuffer.wrap(data), spans[0].offset, spans[0].length))
    }

    @Test
    fun copyBytesRejectsOutOfRange() {
        val buffer = ByteBuffer.wrap(ByteArray(8))
        var threw = false
        try {
            RawContainer.copyBytes(buffer, 4, 8)
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun rawInfoSummaryAndLowResolutionFlag() {
        val normal = RawInfo("ARW", 6000, 4000, 1616, 1080)
        assertEquals("RAW · ARW · 画幅 6000×4000 · 内嵌预览 1616×1080", normal.summary)
        assertFalse(normal.lowResolution)

        val noRawSize = RawInfo("DNG", null, null, 4000, 3000)
        assertEquals("RAW · DNG · 内嵌预览 4000×3000", noRawSize.summary)
        assertFalse(noRawSize.lowResolution)

        // RAW 画幅与预览尺寸一致时不重复显示画幅
        val sameSize = RawInfo("CR2", 1936, 1288, 1936, 1288)
        assertEquals("RAW · CR2 · 内嵌预览 1936×1288", sameSize.summary)

        val tiny = RawInfo("NEF", 6000, 4000, 320, 240)
        assertTrue(tiny.lowResolution)
        assertTrue(tiny.summary.endsWith("（预览分辨率偏低）"))

        // DNG 原生解码：显示原生解码尺寸，且不会被当成「低分辨率预览」
        val native = RawInfo("DNG", 4032, 3024, 4032, 3024, nativeDecode = true)
        assertEquals("RAW · DNG · 原生解码 4032×3024", native.summary)
        assertFalse(native.lowResolution)
    }

    // ------------------------------------------------------------------ 测试辅助

    /**
     * 生成结构合法的 8bit 基线 JPEG（够扫描器走完 SOI → 段 → SOS 熵数据 → EOI）：
     * 带 APP0、SOF0、SOS，熵数据里故意放 FF00 填充字节与 RST0，验证扫描器的跳过逻辑。
     */
    private fun jpegBytes(width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF); out.write(0xD8) // SOI

        // APP0（JFIF）
        val app0 = "JFIF\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(9)
        out.write(0xFF); out.write(0xE0)
        writeU16(out, app0.size + 2, little = false)
        out.write(app0)

        // SOF0：精度 8，高 / 宽，3 个分量
        val sof = ByteArrayOutputStream().apply {
            write(8)
            write((height shr 8) and 0xFF); write(height and 0xFF)
            write((width shr 8) and 0xFF); write(width and 0xFF)
            write(3)
            repeat(3) { write(it + 1); write(0x11); write(0) }
        }.toByteArray()
        out.write(0xFF); out.write(0xC0)
        writeU16(out, sof.size + 2, little = false)
        out.write(sof)

        // SOS
        val sos = byteArrayOf(1, 1, 0, 0, 63, 0)
        out.write(0xFF); out.write(0xDA)
        writeU16(out, sos.size + 2, little = false)
        out.write(sos)

        // 熵数据：普通字节 + FF00 填充 + RST0 重启标记
        repeat(32) { out.write(0x33) }
        out.write(0xFF); out.write(0x00)
        repeat(8) { out.write(0x5A) }
        out.write(0xFF); out.write(0xD0)
        repeat(16) { out.write(0x21) }

        out.write(0xFF); out.write(0xD9) // EOI
        return out.toByteArray()
    }

    /** ISO BMFF 盒子：[size:4 大端][type:4][payload] */
    private fun box(type: String, payload: ByteArray): ByteArray {
        val size = payload.size + 8
        val header = byteArrayOf(
            ((size ushr 24) and 0xFF).toByte(),
            ((size ushr 16) and 0xFF).toByte(),
            ((size ushr 8) and 0xFF).toByte(),
            (size and 0xFF).toByte()
        )
        return header + type.toByteArray(Charsets.US_ASCII) + payload
    }

    /** 手工拼一个最小 JPEG 结构：SOI + SOF(指定 marker/精度) + EOI，用于测试拒绝逻辑 */
    private fun buildFakeJpeg(sofMarker: Int, width: Int, height: Int, precision: Int): ByteArray {
        val sofPayload = ByteArrayOutputStream().apply {
            write(precision)
            write((height shr 8) and 0xFF); write(height and 0xFF)
            write((width shr 8) and 0xFF); write(width and 0xFF)
            write(3) // 3 个分量
            repeat(3) { write(1); write(0x11) }
        }.toByteArray()
        val sofLen = sofPayload.size + 2
        val out = ByteArrayOutputStream()
        out.write(0xFF); out.write(0xD8)
        out.write(0xFF); out.write(sofMarker)
        out.write((sofLen shr 8) and 0xFF); out.write(sofLen and 0xFF)
        out.write(sofPayload)
        out.write(0xFF); out.write(0xD9)
        return out.toByteArray()
    }

    private data class Spec(
        val tag: Int,
        val type: Int,
        val count: Int,
        /** 每个数值单元占的字节数：ASCII / BYTE 为 1，SHORT 为 2，LONG / RATIONAL 为 4 */
        val unit: Int,
        /** 小端编码的负载；大端 TIFF 写出时按 unit 翻转 */
        val data: ByteArray
    )

    private fun asciiSpec(tag: Int, value: String): Spec {
        val data = (value + "\u0000").toByteArray(Charsets.US_ASCII)
        return Spec(tag, 2, data.size, 1, data)
    }

    private fun shortSpec(tag: Int, vararg values: Int): Spec {
        val data = ByteArray(values.size * 2)
        values.forEachIndexed { i, v ->
            data[i * 2] = (v and 0xFF).toByte()
            data[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return Spec(tag, 3, values.size, 2, data)
    }

    private fun longSpec(tag: Int, vararg values: Long): Spec {
        val data = ByteArray(values.size * 4)
        values.forEachIndexed { i, v ->
            for (k in 0 until 4) data[i * 4 + k] = ((v shr (8 * k)) and 0xFF).toByte()
        }
        return Spec(tag, 4, values.size, 4, data)
    }

    private fun rationalSpec(tag: Int, vararg values: Pair<Long, Long>): Spec {
        val data = ByteArray(values.size * 8)
        values.forEachIndexed { i, (num, den) ->
            for (k in 0 until 4) {
                data[i * 8 + k] = ((num shr (8 * k)) and 0xFF).toByte()
                data[i * 8 + 4 + k] = ((den shr (8 * k)) and 0xFF).toByte()
            }
        }
        return Spec(tag, 5, values.size, 4, data)
    }

    private fun bytesSpec(tag: Int, data: ByteArray): Spec =
        Spec(tag, 7, data.size, 1, data)

    /** 按小端 -> 目标端序翻转每个 unit */
    private fun swapUnits(data: ByteArray, unit: Int, little: Boolean): ByteArray {
        if (little || unit <= 1) return data
        val out = data.copyOf()
        var i = 0
        while (i + unit <= out.size) {
            for (k in 0 until unit / 2) {
                val a = out[i + k]
                out[i + k] = out[i + unit - 1 - k]
                out[i + unit - 1 - k] = a
            }
            i += unit
        }
        return out
    }

    private fun writeU16(out: ByteArrayOutputStream, value: Int, little: Boolean) {
        if (little) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
        } else {
            out.write((value shr 8) and 0xFF)
            out.write(value and 0xFF)
        }
    }

    private fun writeU32(out: ByteArrayOutputStream, value: Long, little: Boolean) {
        for (k in 0 until 4) {
            val shift = if (little) 8 * k else 8 * (3 - k)
            out.write(((value shr shift) and 0xFF).toInt())
        }
    }

    /**
     * 序列化一个 IFD：条目区 + 尾部外置数据区。
     * [exifPointer] 非空时，把 tag 0x8769 条目的值改写为 ExifIFD 的偏移。
     */
    private fun serializeIfd(
        specs: List<Spec>,
        startOffset: Int,
        little: Boolean,
        exifPointer: Long?
    ): ByteArray {
        val entriesSize = 2 + specs.size * 12 + 4
        val entries = ByteArrayOutputStream()
        val external = ByteArrayOutputStream()
        var extOffset = startOffset + entriesSize

        writeU16(entries, specs.size, little)
        for (spec in specs) {
            var data = swapUnits(spec.data, spec.unit, little)
            if (spec.tag == 0x8769 && spec.type == 4 && exifPointer != null) {
                val patched = ByteArrayOutputStream()
                writeU32(patched, exifPointer, little)
                data = patched.toByteArray()
            }
            writeU16(entries, spec.tag, little)
            writeU16(entries, spec.type, little)
            writeU32(entries, spec.count.toLong(), little)
            if (data.size <= 4) {
                entries.write(data)
                repeat(4 - data.size) { entries.write(0) }
            } else {
                writeU32(entries, extOffset.toLong(), little)
                external.write(data)
                extOffset += data.size
                if (data.size % 2 != 0) {
                    external.write(0)
                    extOffset += 1
                }
            }
        }
        writeU32(entries, 0L, little) // 下一个 IFD 置空
        entries.write(external.toByteArray())
        return entries.toByteArray()
    }

    /** 拼一个完整 TIFF 文件：头 + IFD0 + 可选 ExifIFD + 尾部附加数据（通常放 JPEG 预览） */
    private fun buildTiff(
        ifd0: List<Spec>,
        exif: List<Spec>,
        trailing: ByteArray,
        little: Boolean = true
    ): ByteArray {
        val withPointer = if (exif.isNotEmpty()) {
            ifd0 + Spec(0x8769, 4, 1, 4, ByteArray(4))
        } else {
            ifd0
        }
        // 先探一次大小（指针内联，不影响 IFD 尺寸），再算出 ExifIFD 起点重新序列化
        val probe = serializeIfd(withPointer, 8, little, 0L)
        val exifOffset = 8 + probe.size
        val ifd0Block = serializeIfd(withPointer, 8, little, exifOffset.toLong())
        val exifBlock = if (exif.isNotEmpty()) serializeIfd(exif, exifOffset, little, null) else ByteArray(0)

        val out = ByteArrayOutputStream()
        if (little) {
            out.write('I'.code); out.write('I'.code)
        } else {
            out.write('M'.code); out.write('M'.code)
        }
        writeU16(out, 42, little)
        writeU32(out, 8L, little)
        out.write(ifd0Block)
        out.write(exifBlock)
        out.write(trailing)
        return out.toByteArray()
    }
}
