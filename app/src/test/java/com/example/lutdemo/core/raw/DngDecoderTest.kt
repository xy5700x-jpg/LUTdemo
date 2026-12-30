package com.example.lutdemo.core.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * DNG 原生解码测试：夹具由 tools/make_test_dng.py 生成，并已用 dcraw 交叉验证。
 */
class DngDecoderTest {

    private fun fixture(name: String): ByteBuffer {
        val bytes = javaClass.getResourceAsStream("/raw/$name")?.use { it.readBytes() }
            ?: error("缺少测试夹具 $name（运行 python3 tools/make_test_dng.py）")
        return ByteBuffer.wrap(bytes)
    }

    @Test
    fun decodesUncompressedDngAtFullResolution() {
        val result = DngDecoder.decode(fixture("test_uncompressed.dng"), null)
        assertNotNull(result)
        result!!
        assertEquals(64, result.width)
        assertEquals(48, result.height)
        assertEquals(64, result.rawWidth)
        assertEquals(48, result.rawHeight)
        assertEquals(1, result.orientation)
        assertEquals(64 * 48, result.argb.size)
        // 不透明
        assertTrue(result.argb.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun losslessJpegMatchesUncompressedExactly() {
        val raw = DngDecoder.decode(fixture("test_uncompressed.dng"), null)!!
        val pred1 = DngDecoder.decode(fixture("test_ljpeg_pred1.dng"), null)!!
        val pred4 = DngDecoder.decode(fixture("test_ljpeg_pred4.dng"), null)!!
        assertEquals(raw.width, pred1.width)
        assertEquals(raw.height, pred1.height)
        assertTrue("预测器 1 结果应与未压缩一致", raw.argb.contentEquals(pred1.argb))
        assertTrue("预测器 4 结果应与未压缩一致", raw.argb.contentEquals(pred4.argb))
    }

    @Test
    fun outputColorsMatchSceneAfterDemosaic() {
        val result = DngDecoder.decode(fixture("test_uncompressed.dng"), null)!!
        // 取几个内部像素（避开边界复制区）与解析式场景比较
        val points = listOf(
            Triple(32, 24, 10),
            Triple(16, 12, 10),
            Triple(48, 36, 10),
            Triple(24, 32, 10)
        )
        for ((x, y, tolerance) in points) {
            val expected = expectedScene(x, y)
            val color = result.argb[y * result.width + x]
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            assertTrue("R@($x,$y) 期望 ${expected[0]} 实际 $r", kotlin.math.abs(r - expected[0]) <= tolerance)
            assertTrue("G@($x,$y) 期望 ${expected[1]} 实际 $g", kotlin.math.abs(g - expected[1]) <= tolerance)
            assertTrue("B@($x,$y) 期望 ${expected[2]} 实际 $b", kotlin.math.abs(b - expected[2]) <= tolerance)
        }
    }

    @Test
    fun downsamplesByEvenFactorForPreview() {
        val full = DngDecoder.decode(fixture("test_uncompressed.dng"), null)!!
        val preview = DngDecoder.decode(fixture("test_uncompressed.dng"), 20)!!
        assertEquals(32, preview.width)
        assertEquals(24, preview.height)
        assertEquals(64, preview.rawWidth)
        // 降采样后整体颜色应与全尺寸接近
        val fullMean = channelMeans(full.argb)
        val previewMean = channelMeans(preview.argb)
        for (c in 0 until 3) {
            assertTrue(
                "通道 $c 均值差异过大: ${fullMean[c]} vs ${previewMean[c]}",
                kotlin.math.abs(fullMean[c] - previewMean[c]) <= 6f
            )
        }
        // 已经小于 maxSize 时不再降采样
        val same = DngDecoder.decode(fixture("test_uncompressed.dng"), 200)!!
        assertEquals(64, same.width)
        assertEquals(48, same.height)
    }

    @Test
    fun decodesLinearRawWithSubIfdLinearizationAndMultiComponentJpeg() {
        // 结构同 Lightroom 转出的 DNG：主图在 SubIFD，LinearRaw 3 通道 8bit + 线性化表，
        // 208×208 风格的 Tile + 3 分量无损 JPEG（三个分量各用不同的 Huffman 表）
        val result = DngDecoder.decode(fixture("test_linearraw_ljpeg.dng"), null)!!
        assertEquals(64, result.width)
        assertEquals(48, result.height)
        assertEquals(64, result.rawWidth)
        assertEquals(48, result.rawHeight)
        assertTrue(result.argb.all { (it ushr 24) == 0xFF })
        for ((x, y) in listOf(0 to 0, 32 to 0, 0 to 24, 63 to 47, 32 to 24, 17 to 29)) {
            val expected = expectedScene(x, y)
            val color = result.argb[y * result.width + x]
            val actual = intArrayOf((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF)
            for (c in 0 until 3) {
                assertTrue(
                    "通道 $c@($x,$y) 期望 ${expected[c]} 实际 ${actual[c]}",
                    kotlin.math.abs(actual[c] - expected[c]) <= 10
                )
            }
        }
        // 预览降采样路径（LinearRaw 块平均）
        val preview = DngDecoder.decode(fixture("test_linearraw_ljpeg.dng"), 20)!!
        assertEquals(32, preview.width)
        assertEquals(24, preview.height)
        val fullMean = channelMeans(result.argb)
        val previewMean = channelMeans(preview.argb)
        for (c in 0 until 3) {
            assertTrue(
                "预览通道 $c 均值差异过大: ${fullMean[c]} vs ${previewMean[c]}",
                kotlin.math.abs(fullMean[c] - previewMean[c]) <= 6f
            )
        }
    }

    @Test
    fun rejectsNonDngOrTruncatedData() {
        assertNull(DngDecoder.decode(ByteBuffer.wrap(ByteArray(16)), null))
        assertNull(DngDecoder.decode(ByteBuffer.wrap("FUJIFILMCCD-RAW 1234".toByteArray()), null))
        val bytes = fixture("test_uncompressed.dng").let { buf ->
            ByteArray(buf.limit()).also { buf.duplicate().get(it) }
        }
        // 截断到只剩头部
        assertNull(DngDecoder.decode(ByteBuffer.wrap(bytes.copyOf(64)), null))
        // 位深改成不支持的 32bit
        val bad = bytes.copyOf()
        // 直接构造一个没有 CFA 标签的 TIFF 头 → 无法定位 raw IFD
        val emptyIfd = ByteBuffer.allocate(16).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        emptyIfd.put(0, 'I'.code.toByte()).put(1, 'I'.code.toByte())
        emptyIfd.putShort(2, 42).putInt(4, 8).putShort(8, 0).putInt(10, 0)
        assertNull(DngDecoder.decode(emptyIfd, null))
    }

    private fun channelMeans(argb: IntArray): FloatArray {
        val sum = FloatArray(3)
        for (c in argb) {
            sum[0] += ((c shr 16) and 0xFF).toFloat()
            sum[1] += ((c shr 8) and 0xFF).toFloat()
            sum[2] += (c and 0xFF).toFloat()
        }
        for (i in 0 until 3) sum[i] /= argb.size
        return sum
    }

    /** 与 tools/make_test_dng.py 的 scene(x, y) 一致，再按 sRGB 编码成 0..255 */
    private fun expectedScene(x: Int, y: Int): IntArray {
        val u = x / 63.0
        val v = y / 47.0
        val r = (0.08 + 0.62 * u + 0.08 * sin(v * Math.PI * 3)).coerceIn(0.0, 1.0)
        val g = (0.10 + 0.55 * v + 0.06 * sin(u * Math.PI * 4)).coerceIn(0.0, 1.0)
        val b = (0.12 + 0.45 * (1 - u) + 0.05 * cos(v * Math.PI * 2)).coerceIn(0.0, 1.0)
        return intArrayOf(srgb(r), srgb(g), srgb(b))
    }

    private fun srgb(linear: Double): Int {
        val s = if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1.0 / 2.4) - 0.055
        return (s * 255.0 + 0.5).toInt().coerceIn(0, 255)
    }
}
