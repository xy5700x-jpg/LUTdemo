package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.core.params.SplitTone
import com.example.lutdemo.core.params.ToneCurve
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 调色总管（ColorGrader）测试：整体管线、分条一致性、count 边界。
 */
class ColorGraderTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun red(p: Int) = (p shr 16) and 0xFF
    private fun green(p: Int) = (p shr 8) and 0xFF
    private fun blue(p: Int) = p and 0xFF

    @Test
    fun neutralParamsReturnNullPrepared() {
        assertNull(ColorGrader.prepare(EditParams()))
    }

    @Test
    fun exposureBrightensThroughGrader() {
        val params = EditParams(adjustments = Adjustments(exposure = 50f))
        val prepared = ColorGrader.prepare(params)
        assertNotNull(prepared)
        val pixels = IntArray(4) { argb(64, 64, 64) }
        ColorGrader.apply(pixels, width = 2, rows = 2, prepared = prepared!!)
        assertTrue(red(pixels[0]) > 64)
    }

    @Test
    fun onlyProcessesFirstCountPixels() {
        val params = EditParams(adjustments = Adjustments(saturation = -100f))
        val prepared = ColorGrader.prepare(params)!!
        val original = argb(200, 50, 20)
        val pixels = IntArray(4) { original }
        ColorGrader.apply(pixels, width = 2, rows = 2, prepared = prepared, count = 2)
        for (i in 0 until 2) {
            assertEquals(red(pixels[i]), green(pixels[i]))
            assertEquals(green(pixels[i]), blue(pixels[i]))
        }
        for (i in 2 until 4) {
            assertEquals("超出 count 的像素不应被改动", original, pixels[i])
        }
    }

    @Test
    fun fullParamPipelineRunsAndKeepsAlpha() {
        val params = EditParams(
            adjustments = Adjustments(
                exposure = 10f, contrast = 15f, highlights = -20f, shadows = 15f,
                temperature = 10f, vibrance = 15f, grain = 30f, vignette = 20f
            ),
            toneCurve = ToneCurve(
                master = listOf(CurvePoint(0f, 0.03f), CurvePoint(0.5f, 0.52f), CurvePoint(1f, 0.96f))
            ),
            hsl = HslAdjustments().withBand(HslColor.BLUE, HslBand(saturation = -30f)),
            colorGrading = ColorGrading(
                shadows = SplitTone(200f, 20f),
                highlights = SplitTone(35f, 15f)
            )
        )
        val prepared = ColorGrader.prepare(params)
        assertNotNull(prepared)
        val pixels = IntArray(8 * 6) { i -> argb((i * 9) % 256, (i * 5) % 256, (i * 3) % 256, a = 200) }
        ColorGrader.apply(pixels, 8, 6, prepared!!)
        for (p in pixels) {
            assertEquals(200, (p ushr 24) and 0xFF)
        }
    }

    @Test
    fun bandProcessingMatchesFullImageForAllOps() {
        val width = 24
        val height = 16
        val template = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            argb((x * 10) % 256, (y * 15) % 256, ((x + y) * 7) % 256)
        }
        val params = EditParams(
            adjustments = Adjustments(
                brightness = 5f, exposure = 8f, contrast = 12f, highlights = -25f, shadows = 20f,
                whites = 6f, blacks = -10f, temperature = 12f, tint = -8f,
                vibrance = 18f, saturation = -5f, grain = 45f, grainSize = 60f, vignette = 35f
            ),
            toneCurve = ToneCurve(
                master = listOf(
                    CurvePoint(0f, 0.04f), CurvePoint(0.3f, 0.26f),
                    CurvePoint(0.7f, 0.78f), CurvePoint(1f, 0.95f)
                )
            ),
            hsl = HslAdjustments()
                .withBand(HslColor.RED, HslBand(hue = 20f, saturation = 30f, luminance = 10f))
                .withBand(HslColor.BLUE, HslBand(saturation = -40f)),
            colorGrading = ColorGrading(
                shadows = SplitTone(210f, 25f),
                midtones = SplitTone(40f, 10f),
                highlights = SplitTone(35f, 20f),
                balance = 15f
            )
        )
        val prepared = ColorGrader.prepare(params)!!
        val full = template.copyOf()
        ColorGrader.apply(full, width, height, prepared)

        val banded = template.copyOf()
        val bandHeight = 7
        val first = banded.copyOfRange(0, width * bandHeight)
        ColorGrader.apply(first, width, bandHeight, prepared, yOffset = 0, fullHeight = height, count = first.size)
        System.arraycopy(first, 0, banded, 0, first.size)
        val second = banded.copyOfRange(width * bandHeight, width * height)
        ColorGrader.apply(
            second, width, height - bandHeight, prepared,
            yOffset = bandHeight, fullHeight = height, count = second.size
        )
        System.arraycopy(second, 0, banded, width * bandHeight, second.size)

        assertArrayEquals("分条带处理必须与整图处理逐像素一致", full, banded)
    }

    @Test
    fun vignetteDarkensCornersMoreThanCenter() {
        val params = EditParams(adjustments = Adjustments(vignette = 100f))
        val prepared = ColorGrader.prepare(params)!!
        val width = 21
        val height = 21
        val pixels = IntArray(width * height) { argb(200, 200, 200) }
        ColorGrader.apply(pixels, width, height, prepared)
        val center = pixels[(height / 2) * width + width / 2]
        val corner = pixels[0]
        assertTrue("中心应比四角亮", red(center) > red(corner))
        assertEquals(200, red(center))
    }

    @Test
    fun saturationMinus100ThroughFullGraderMakesGray() {
        val params = EditParams(adjustments = Adjustments(saturation = -100f))
        val prepared = ColorGrader.prepare(params)!!
        val pixels = IntArray(1) { argb(180, 90, 40) }
        ColorGrader.apply(pixels, 1, 1, prepared)
        val p = pixels[0]
        assertEquals(red(p), green(p))
        assertEquals(green(p), blue(p))
    }
}
