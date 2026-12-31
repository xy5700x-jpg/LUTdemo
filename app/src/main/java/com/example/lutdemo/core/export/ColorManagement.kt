package com.example.lutdemo.core.export

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 色彩管理与版权元数据（纯 Kotlin，可 JVM 单测）。
 *
 * - 生成最小合规的 ICC v2 显示器 profile（sRGB / Display P3，D50 适配原色 + 曲线 + 描述）；
 * - 把 profile 插进 JPEG APP2「ICC_PROFILE」段，广色域出片时带上色彩空间说明；
 * - 把作者 / 版权写进 XMP（APP1）包，兼容 Lightroom / Photoshop 的 IPTC 扩展字段。
 *
 * 这些操作只在已编码的 JPEG 字节流上插段，不解码 / 重新压缩像素，画质零损失。
 */
object ColorManagement {

    const val ICC_MARKER = "ICC_PROFILE\u0000"
    const val XMP_MARKER = "http://ns.adobe.com/xap/1.0/\u0000"

    /** 内置色彩空间 */
    enum class Space(val label: String, val description: String) {
        SRGB("sRGB", "sRGB IEC61966-2.1"),
        DISPLAY_P3("Display P3", "Display P3")
    }

    /** 生成 ICC profile 字节 */
    fun iccProfile(space: Space): ByteArray {
        val tags = linkedMapOf<String, ByteArray>()
        tags["desc"] = descType(space.description)
        tags["wtpt"] = xyzType(0.9642f, 1.0f, 0.8249f) // D50
        val (r, g, b) = primaries(space)
        tags["rXYZ"] = xyzType(r[0], r[1], r[2])
        tags["gXYZ"] = xyzType(g[0], g[1], g[2])
        tags["bXYZ"] = xyzType(b[0], b[1], b[2])
        val gamma = if (space == Space.SRGB) 2.2f else 2.6f
        val curve = curvType(gamma)
        tags["rTRC"] = curve
        tags["gTRC"] = curve
        tags["bTRC"] = curve
        tags["cprt"] = textType("LUTdemo")

        val header = ByteBuffer.allocate(128).order(ByteOrder.BIG_ENDIAN)
        val tagCount = tags.size
        var offset = 128 + 4 + tagCount * 12
        val data = ByteArray(tags.values.sumOf { aligned(it.size) })
        val table = ByteBuffer.allocate(4 + tagCount * 12).order(ByteOrder.BIG_ENDIAN)
        table.putInt(tagCount)
        var pos = 0
        for ((sig, bytes) in tags) {
            table.put(sig.toByteArray(Charsets.US_ASCII))
            table.putInt(offset + pos)
            table.putInt(bytes.size)
            System.arraycopy(bytes, 0, data, pos, bytes.size)
            pos += aligned(bytes.size)
        }
        val size = 128 + table.array().size + data.size
        header.putInt(size)
        header.putInt(0) // preferred CMM
        header.putInt(0x02400000) // v2.4
        header.put("mntr".toByteArray())
        header.put("RGB ".toByteArray())
        header.put("XYZ ".toByteArray())
        header.put(ByteArray(12)) // 日期
        header.put("acsp".toByteArray())
        header.putInt(0) // platform
        header.putInt(0) // flags
        header.putInt(0) // manufacturer
        header.putInt(0) // model
        header.putLong(0) // attributes
        header.putInt(0) // rendering intent
        header.putInt(0x0000F6D6); header.putInt(0x00010000); header.putInt(0x0000D32D) // D50
        header.putInt(0) // creator
        header.put(ByteArray(16 + 28))
        return header.array() + table.array() + data
    }

    /** 在 SOI 之后插入 APP2 ICC_PROFILE 段；profile 超过 64KB 时自动分段 */
    fun injectIcc(jpeg: ByteArray, profile: ByteArray): ByteArray {
        if (jpeg.size < 2 || (jpeg[0] != 0xFF.toByte() || jpeg[1] != 0xD8.toByte())) return jpeg
        val maxPayload = 65533 - ICC_MARKER.length - 2
        val chunks = profile.asList().chunked(maxPayload.coerceAtLeast(1))
        if (chunks.isEmpty()) return jpeg
        var out = jpeg.copyOfRange(0, 2)
        chunks.forEachIndexed { index, chunk ->
            val payload = ICC_MARKER.toByteArray(Charsets.US_ASCII) +
                byteArrayOf((index + 1).toByte(), chunks.size.toByte()) +
                chunk.toByteArray()
            out += segment(0xE2, payload)
        }
        out += jpeg.copyOfRange(2, jpeg.size)
        return out
    }

    /** 生成含 IPTC 扩展字段的 XMP 包 */
    fun buildXmp(creator: String, rights: String): String {
        val c = escape(creator.trim())
        val r = escape(rights.trim())
        return "<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>" +
            "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">" +
            "<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">" +
            "<rdf:Description rdf:about=\"\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:xmpRights=\"http://ns.adobe.com/xap/1.0/rights/\" " +
            "xmlns:photoshop=\"http://ns.adobe.com/photoshop/1.0/\">" +
            "<dc:creator><rdf:Seq><rdf:li>$c</rdf:li></rdf:Seq></dc:creator>" +
            "<dc:rights><rdf:Alt><rdf:li xml:lang=\"x-default\">$r</rdf:li></rdf:Alt></dc:rights>" +
            "<xmpRights:Marked>${if (r.isBlank()) "False" else "True"}</xmpRights:Marked>" +
            "<xmpRights:UsageTerms><rdf:Alt><rdf:li xml:lang=\"x-default\">$r</rdf:li></rdf:Alt></xmpRights:UsageTerms>" +
            "<photoshop:Credit>$c</photoshop:Credit>" +
            "</rdf:Description></rdf:RDF></x:xmpmeta>" +
            "<?xpacket end=\"w\"?>"
    }

    /** 在 SOI 之后插入 APP1 XMP 段 */
    fun injectXmp(jpeg: ByteArray, xmp: String): ByteArray {
        if (jpeg.size < 2 || jpeg[0] != 0xFF.toByte() || jpeg[1] != 0xD8.toByte()) return jpeg
        val bytes = xmp.toByteArray(Charsets.UTF_8)
        if (bytes.size > 65500) return jpeg
        val payload = XMP_MARKER.toByteArray(Charsets.US_ASCII) + bytes
        return jpeg.copyOfRange(0, 2) + segment(0xE1, payload) + jpeg.copyOfRange(2, jpeg.size)
    }

    /** 一次完成 ICC + XMP 注入（顺序固定：XMP 在前，ICC 在后） */
    fun decorate(
        jpeg: ByteArray,
        space: Space,
        embedIcc: Boolean,
        creator: String = "",
        rights: String = ""
    ): ByteArray {
        var out = jpeg
        if (creator.isNotBlank() || rights.isNotBlank()) {
            out = injectXmp(out, buildXmp(creator, rights))
        }
        if (embedIcc) out = injectIcc(out, iccProfile(space))
        return out
    }

    private fun segment(marker: Int, payload: ByteArray): ByteArray {
        val len = payload.size + 2
        return byteArrayOf(0xFF.toByte(), marker.toByte(), (len shr 8).toByte(), len.toByte()) + payload
    }

    private fun aligned(size: Int): Int = (size + 3) and 3.inv()

    private fun xyzType(x: Float, y: Float, z: Float): ByteArray {
        val b = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN)
        b.put("XYZ ".toByteArray())
        b.putInt(0)
        b.putInt((x * 65536).toInt()); b.putInt((y * 65536).toInt()); b.putInt((z * 65536).toInt())
        return b.array()
    }

    private fun curvType(gamma: Float): ByteArray {
        val b = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN)
        b.put("curv".toByteArray()); b.putInt(0); b.putInt(1)
        b.putShort((gamma * 256).toInt().toShort())
        b.putShort(0)
        return b.array()
    }

    private fun textType(text: String): ByteArray =
        "text".toByteArray() + ByteArray(4) + text.toByteArray(Charsets.US_ASCII) + byteArrayOf(0)

    private fun descType(text: String): ByteArray {
        val ascii = text.toByteArray(Charsets.US_ASCII)
        val b = ByteBuffer.allocate(12 + ascii.size + 1 + 76).order(ByteOrder.BIG_ENDIAN)
        b.put("desc".toByteArray()); b.putInt(0); b.putInt(ascii.size)
        b.put(ascii); b.put(0)
        return b.array()
    }

    private fun primaries(space: Space): Triple<FloatArray, FloatArray, FloatArray> =
        if (space == Space.SRGB) {
            Triple(
                floatArrayOf(0.4360f, 0.2225f, 0.0139f),
                floatArrayOf(0.3851f, 0.7169f, 0.0971f),
                floatArrayOf(0.1431f, 0.0606f, 0.7141f)
            )
        } else {
            Triple(
                floatArrayOf(0.5151f, 0.2412f, -0.0011f),
                floatArrayOf(0.2920f, 0.6922f, 0.0419f),
                floatArrayOf(0.1571f, 0.0666f, 0.7841f)
            )
        }

    private fun escape(text: String): String = text
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")
}
