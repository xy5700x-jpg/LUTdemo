package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.core.params.SplitTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨通道颜色运算测试：饱和度 / 自然饱和度 / 混色 / 色彩分级。
 */
class ColorOpsTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun red(p: Int) = (p shr 16) and 0xFF
    private fun green(p: Int) = (p shr 8) and 0xFF
    private fun blue(p: Int) = p and 0xFF
    private fun alpha(p: Int) = (p ushr 24) and 0xFF
    private fun chroma(p: Int) = maxOf(red(p), green(p), blue(p)) - minOf(red(p), green(p), blue(p))

    private fun run(
        pixels: IntArray,
        adj: Adjustments = Adjustments(),
        hsl: HslAdjustments = HslAdjustments(),
        grading: ColorGrading = ColorGrading()
    ): IntArray {
        val ops = ColorOps.from(adj, hsl, grading)
        val array = pixels.copyOf()
        ops?.apply(array, array.size)
        return array
    }

    @Test
    fun neutralParamsReturnNull() {
        assertNull(ColorOps.from(Adjustments(), HslAdjustments(), ColorGrading()))
    }

    @Test
    fun saturationMinus100TurnsGray() {
        val out = run(intArrayOf(argb(200, 60, 30)), adj = Adjustments(saturation = -100f))[0]
        assertEquals(red(out), green(out))
        assertEquals(green(out), blue(out))
        assertEquals(255, alpha(out))
    }

    @Test
    fun saturationPlus100IncreasesChroma() {
        val before = argb(150, 120, 110)
        val after = run(intArrayOf(before), adj = Adjustments(saturation = 100f))[0]
        assertTrue(chroma(after) > chroma(before))
        assertEquals(255, alpha(after))
    }

    @Test
    fun vibranceBoostsLowSaturationMoreThanHighSaturation() {
        val low = argb(200, 180, 180)
        val high = argb(255, 0, 0)
        val out = run(intArrayOf(low, high), adj = Adjustments(vibrance = 100f))
        val lowGain = chroma(out[0]).toFloat() / chroma(low)
        val highGain = chroma(out[1]).toFloat() / chroma(high)
        assertTrue("低饱和像素提升应更明显", lowGain > highGain)
        assertTrue(lowGain > 1f)
        // 已经全饱和的纯红不再继续加饱和
        assertEquals(255, red(out[1]))
        assertEquals(0, green(out[1]))
        assertEquals(0, blue(out[1]))
    }

    @Test
    fun vibranceNegativeDesaturates() {
        val before = argb(200, 100, 100)
        val after = run(intArrayOf(before), adj = Adjustments(vibrance = -100f))[0]
        assertTrue(chroma(after) < chroma(before))
    }

    @Test
    fun redBandHueShiftMovesRedTowardOrange() {
        val hsl = HslAdjustments().withBand(HslColor.RED, HslBand(hue = 100f))
        val out = run(intArrayOf(argb(255, 0, 0)), hsl = hsl)[0]
        assertTrue("红色应偏向橙（绿通道升高）", green(out) > 30)
        assertTrue("整体仍是暖色", red(out) > 200)
        assertTrue("几乎不应偏蓝", blue(out) < 20)
    }

    @Test
    fun blueBandDesaturationOnlyAffectsBlue() {
        val hsl = HslAdjustments().withBand(HslColor.BLUE, HslBand(saturation = -100f))
        val out = run(intArrayOf(argb(255, 0, 0), argb(0, 0, 255)), hsl = hsl)
        // 纯红不受蓝色系影响
        assertEquals(255, red(out[0]))
        assertEquals(0, green(out[0]))
        assertEquals(0, blue(out[0]))
        // 纯蓝被完全去色
        assertEquals(red(out[1]), green(out[1]))
        assertEquals(green(out[1]), blue(out[1]))
    }

    @Test
    fun yellowBandLuminanceAffectsYellow() {
        val hsl = HslAdjustments().withBand(HslColor.YELLOW, HslBand(luminance = 100f))
        val out = run(intArrayOf(argb(200, 200, 0)), hsl = hsl)[0]
        assertTrue("黄色明度提升后应更亮", red(out) > 200 && green(out) > 200)
    }

    @Test
    fun gradingShadowsTintsOnlyDarkPixels() {
        val grading = ColorGrading(shadows = SplitTone(hue = 240f, saturation = 100f))
        val dark = argb(40, 40, 40)
        val light = argb(220, 220, 220)
        val out = run(intArrayOf(dark, light), grading = grading)
        assertTrue("暗部应被染蓝", blue(out[0]) > red(out[0]))
        assertEquals("亮部不受阴影着色影响", 220, red(out[1]))
        assertEquals(220, green(out[1]))
        assertEquals(220, blue(out[1]))
    }

    @Test
    fun gradingHighlightsTintsOnlyBrightPixels() {
        val grading = ColorGrading(highlights = SplitTone(hue = 30f, saturation = 100f))
        val dark = argb(30, 30, 30)
        val light = argb(230, 230, 230)
        val out = run(intArrayOf(dark, light), grading = grading)
        assertEquals(30, red(out[0]))
        assertEquals(30, green(out[0]))
        assertEquals(30, blue(out[0]))
        assertTrue("高光应被染暖", red(out[1]) > blue(out[1]))
    }

    @Test
    fun gradingMidtonesTouchMidGray() {
        val grading = ColorGrading(midtones = SplitTone(hue = 120f, saturation = 100f))
        val out = run(intArrayOf(argb(128, 128, 128)), grading = grading)[0]
        assertTrue(green(out) > red(out))
        assertTrue(green(out) > blue(out))
    }

    @Test
    fun gradingBalanceShiftsWeightBetweenShadowsAndHighlights() {
        val grading = ColorGrading(
            shadows = SplitTone(240f, 100f),
            highlights = SplitTone(30f, 100f)
        )
        val pixel = intArrayOf(argb(128, 128, 128))
        val towardShadows = run(pixel, grading = grading.copy(balance = -100f))[0]
        val towardHighlights = run(pixel, grading = grading.copy(balance = 100f))[0]
        assertTrue("负平衡应更偏阴影蓝", blue(towardShadows) > red(towardShadows))
        assertTrue("正平衡应更偏高光暖", red(towardHighlights) > blue(towardHighlights))
    }

    @Test
    fun alphaIsPreserved() {
        val out = run(intArrayOf(argb(200, 100, 50, a = 128)), adj = Adjustments(saturation = 50f))[0]
        assertEquals(128, alpha(out))
    }

    @Test
    fun extremeParamsDoNotProduceInvalidPixels() {
        val hsl = HslAdjustments().withBand(HslColor.RED, HslBand(100f, 100f, 100f))
            .withBand(HslColor.ORANGE, HslBand(100f, -100f, -100f))
        val grading = ColorGrading(
            shadows = SplitTone(0f, 100f),
            midtones = SplitTone(180f, 100f),
            highlights = SplitTone(300f, 100f)
        )
        val out = run(
            intArrayOf(argb(255, 0, 0), argb(0, 0, 255), argb(128, 128, 128)),
            adj = Adjustments(saturation = 100f, vibrance = 100f),
            hsl = hsl,
            grading = grading
        )
        for (p in out) {
            assertEquals(255, alpha(p))
            assertTrue(red(p) in 0..255 && green(p) in 0..255 && blue(p) in 0..255)
        }
    }
}
