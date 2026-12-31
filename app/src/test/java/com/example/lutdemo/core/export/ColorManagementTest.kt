package com.example.lutdemo.core.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ColorManagementTest {

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())

    @Test
    fun `生成的 ICC profile 头合法且大小自洽`() {
        for (space in ColorManagement.Space.entries) {
            val p = ColorManagement.iccProfile(space)
            assertTrue(p.size > 128)
            val b = ByteBuffer.wrap(p).order(ByteOrder.BIG_ENDIAN)
            assertEquals(p.size, b.getInt(0))
            assertEquals(0x02400000, b.getInt(8))
            assertEquals("acsp", String(p.copyOfRange(36, 40), Charsets.US_ASCII))
            val count = b.getInt(128)
            assertEquals(9, count)
        }
    }

    @Test
    fun `P3 与 sRGB 的原色矩阵不同`() {
        val srgb = ColorManagement.iccProfile(ColorManagement.Space.SRGB)
        val p3 = ColorManagement.iccProfile(ColorManagement.Space.DISPLAY_P3)
        assertTrue(srgb.size > 128 && p3.size > 128)
        assertTrue(!srgb.contentEquals(p3)) // 描述与原色矩阵不同
    }

    @Test
    fun `APP2 ICC 段插在 SOI 之后且原字节不变`() {
        val out = ColorManagement.injectIcc(jpeg, ColorManagement.iccProfile(ColorManagement.Space.SRGB))
        assertTrue(out.size > jpeg.size)
        assertEquals(0xFF.toByte(), out[0]); assertEquals(0xD8.toByte(), out[1])
        assertEquals(0xE2.toByte(), out[3])
        val marker = String(out.copyOfRange(6, 18), Charsets.US_ASCII)
        assertEquals("ICC_PROFILE\u0000", marker)
        assertEquals(1.toByte(), out[18]) // 段序号
        assertEquals(1.toByte(), out[19]) // 总段数
        // 尾部仍是原始 EOI
        assertEquals(0xFF.toByte(), out[out.size - 2])
        assertEquals(0xD9.toByte(), out[out.size - 1])
    }

    @Test
    fun `非 JPEG 不注入`() {
        val raw = byteArrayOf(1, 2, 3)
        assertTrue(ColorManagement.injectIcc(raw, ByteArray(10)).contentEquals(raw))
        assertTrue(ColorManagement.injectXmp(raw, "<x/>").contentEquals(raw))
    }

    @Test
    fun `XMP 包含 IPTC 版权字段并转义特殊字符`() {
        val xmp = ColorManagement.buildXmp("A & B", "© 2026 <me>")
        assertTrue(xmp.contains("dc:creator"))
        assertTrue(xmp.contains("dc:rights"))
        assertTrue(xmp.contains("xmpRights:Marked"))
        assertTrue(xmp.contains("A &amp; B"))
        assertTrue(xmp.contains("&lt;me&gt;"))
        assertTrue(xmp.contains("xmpRights:Marked>True"))
    }

    @Test
    fun `APP1 XMP 段插在 SOI 之后`() {
        val out = ColorManagement.injectXmp(jpeg, "<x:xmpmeta/>")
        assertEquals(0xFF.toByte(), out[0]); assertEquals(0xD8.toByte(), out[1])
        assertEquals(0xE1.toByte(), out[3])
        val marker = String(out.copyOfRange(6, 35), Charsets.US_ASCII)
        assertEquals(ColorManagement.XMP_MARKER, marker)
        assertEquals(0xD9.toByte(), out[out.size - 1])
    }

    @Test
    fun `decorate 一次完成 XMP 与 ICC 注入`() {
        val out = ColorManagement.decorate(
            jpeg, ColorManagement.Space.DISPLAY_P3, true, "作者", "版权"
        )
        val text = String(out, Charsets.ISO_8859_1)
        assertTrue(text.contains("http://ns.adobe.com/xap/1.0/"))
        assertTrue(text.contains("ICC_PROFILE"))
        assertTrue(out.size > jpeg.size + 200)
    }
}
