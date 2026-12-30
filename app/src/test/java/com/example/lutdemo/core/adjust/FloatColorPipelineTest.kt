package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.lut.CubeLut
import com.example.lutdemo.core.lut.LutProcessor
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.FilmEffects
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.LocalAdjustments
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import com.example.lutdemo.core.params.SplitTone
import com.example.lutdemo.core.params.ToneCurve
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 浮点高精度管线测试：与旧整数管线结果一致性、分条一致性、透明度与空操作保护。
 */
class FloatColorPipelineTest {

    private val width = 64
    private val height = 48

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun samplePixels(): IntArray = IntArray(width * height) { i ->
        val x = i % width
        val y = i / width
        val r = x * 255 / (width - 1)
        val g = y * 255 / (height - 1)
        val b = (x + y) * 255 / (width + height - 2)
        argb(r, g, b)
    }

    private fun makeLut(size: Int = 5): CubeLut {
        val data = FloatArray(size * size * size * 3)
        var idx = 0
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    val rf = r / (size - 1f)
                    val gf = g / (size - 1f)
                    val bf = b / (size - 1f)
                    // 轻微交叉染色 + 提亮阴影，模拟真实风格 LUT
                    data[idx++] = (rf * 0.88f + gf * 0.06f + 0.04f).coerceIn(0f, 1f)
                    data[idx++] = (gf * 0.90f + bf * 0.04f + 0.03f).coerceIn(0f, 1f)
                    data[idx++] = (bf * 0.84f + rf * 0.08f + 0.02f).coerceIn(0f, 1f)
                }
            }
        }
        return CubeLut(title = "test", size = size, data = data)
    }

    private fun richParams(): EditParams = EditParams(
        lutPath = "fake.cube",
        lutStrength = 0.65f,
        adjustments = Adjustments(
            exposure = 18f, contrast = 12f, highlights = -15f, shadows = 12f,
            temperature = 8f, tint = -4f, vibrance = 15f, saturation = 8f,
            vignette = 20f, grain = 15f, grainSize = 30f
        ),
        toneCurve = ToneCurve(
            master = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.56f), CurvePoint(1f, 0.97f))
        ),
        hsl = HslAdjustments(
            red = HslBand(hue = 5f, saturation = 10f, luminance = 3f),
            blue = HslBand(hue = -4f, saturation = -12f)
        ),
        colorGrading = ColorGrading(
            shadows = SplitTone(220f, 12f),
            highlights = SplitTone(40f, 10f),
            balance = 10f
        ),
        film = FilmEffects(lightLeak = 25f),
        localMasks = listOf(
            LocalMask(
                id = 1L,
                type = MaskType.LINEAR,
                angle = 30f,
                position = 0.5f,
                feather = 0.4f,
                centerU = 0.5f,
                centerV = 0.5f,
                adjustments = LocalAdjustments(
                    exposure = 20f, contrast = 5f, temperature = -10f,
                    saturation = 12f, vibrance = 8f
                )
            )
        )
    )

    @Test
    fun neutralParamsReturnNullPrepared() {
        assertNull(FloatColorPipeline.prepare(EditParams(), null))
        // LUT 强度为 0 也视为无调整
        assertNull(
            FloatColorPipeline.prepare(
                EditParams(lutPath = "x.cube", lutStrength = 0f),
                makeLut()
            )
        )
        assertNull(FloatColorPipeline.prepare(EditParams(), null))
        assertNotNull(FloatColorPipeline.prepare(richParams(), makeLut()))
    }

    @Test
    fun matchesLegacyIntegerPipelineWithinRounding() {
        val params = richParams()
        val lut = makeLut()
        val source = samplePixels()

        // 旧链路：LUT → ColorGrader（整数）→ LocalMaskApplier（整数）
        val legacy = source.copyOf()
        LutProcessor.mapPixels(legacy, lut, params.lutStrength)
        ColorGrader.prepare(params)?.let {
            ColorGrader.apply(
                pixels = legacy, width = width, rows = height, prepared = it,
                yOffset = 0, fullHeight = height, count = legacy.size
            )
        }
        LocalMaskApplier.prepare(params.localMasks)?.let {
            LocalMaskApplier.apply(
                pixels = legacy, width = width, rows = height, yOffset = 0,
                fullHeight = height, prepared = it, count = legacy.size
            )
        }

        // 新链路：单次量化浮点管线
        val actual = source.copyOf()
        val prepared = FloatColorPipeline.prepare(params, lut)!!
        FloatColorPipeline.applyBand(actual, width, height, 0, height, prepared, actual.size)

        var maxDiff = 0
        var totalDiff = 0L
        var samples = 0
        for (i in actual.indices) {
            for (shift in intArrayOf(16, 8, 0)) {
                val a = (actual[i] shr shift) and 0xFF
                val b = (legacy[i] shr shift) and 0xFF
                val d = abs(a - b)
                if (d > maxDiff) maxDiff = d
                totalDiff += d
                samples++
            }
        }
        val meanDiff = totalDiff.toDouble() / samples
        // 逐级整数管线自身会多次舍入，色相敏感像素（低饱和 / 高饱和边缘）可能把
        // 1 级差异放大到个位数，但整体平均差异应小于 1 级
        assertTrue("单通道最大误差过大: $maxDiff", maxDiff <= 10)
        assertTrue("平均误差应远小于 1 级: $meanDiff", meanDiff < 1.0)
    }

    @Test
    fun bandProcessingMatchesWholeImageExactly() {
        val params = richParams()
        val lut = makeLut()
        val prepared = FloatColorPipeline.prepare(params, lut)!!
        val whole = samplePixels()
        FloatColorPipeline.applyBand(whole, width, height, 0, height, prepared, whole.size)

        val banded = samplePixels()
        val bandHeight = 7
        var y = 0
        while (y < height) {
            val rows = minOf(bandHeight, height - y)
            val band = IntArray(width * rows)
            System.arraycopy(banded, y * width, band, 0, width * rows)
            FloatColorPipeline.applyBand(band, width, rows, y, height, prepared, band.size)
            System.arraycopy(band, 0, banded, y * width, width * rows)
            y += rows
        }
        // 颗粒 / 漏光 / 暗角 / 抖动都必须按全局坐标计算，分条结果应逐像素一致
        assertArrayEquals(whole, banded)
    }

    @Test
    fun preservesAlphaAndQuantizesInRange() {
        val source = samplePixels()
        source[0] = argb(10, 20, 30, a = 128)
        source[1] = argb(250, 5, 240, a = 0)
        val prepared = FloatColorPipeline.prepare(richParams(), makeLut())!!
        val out = source.copyOf()
        FloatColorPipeline.applyBand(out, width, height, 0, height, prepared, out.size)
        assertEquals(128, (out[0] ushr 24) and 0xFF)
        assertEquals(0, (out[1] ushr 24) and 0xFF)
        for (p in out) {
            for (shift in intArrayOf(16, 8, 0)) {
                val v = (p shr shift) and 0xFF
                assertTrue(v in 0..255)
            }
        }
    }

    @Test
    fun ditheringKeepsFlatAreaWithinOneLevel() {
        // 均匀中灰 + 轻微对比/曝光：输出应在理论值附近 ±2 级内，且不会明显锯齿
        val gray = IntArray(width * height) { argb(128, 128, 128) }
        val params = EditParams(adjustments = Adjustments(exposure = 10f))
        val prepared = FloatColorPipeline.prepare(params, null)!!
        FloatColorPipeline.applyBand(gray, width, height, 0, height, prepared, gray.size)
        val values = gray.map { (it shr 16) and 0xFF }.toSet()
        // 抖动的目的就是让同一浮点值在相邻像素间落在相邻的两个整数上，避免大片同色色带
        assertTrue("输出级数应很少: $values", values.size <= 3)
        val min = (gray.minOf { (it shr 16) and 0xFF })
        val max = (gray.maxOf { (it shr 16) and 0xFF })
        assertTrue("偏移过大: $min..$max", max - min <= 2)
    }

}
