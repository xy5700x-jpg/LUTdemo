package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.CurveChannel
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.ToneCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 逐通道色调 LUT 生成器测试。
 */
class ToneLutBuilderTest {

    @Test
    fun neutralParamsProduceIdentityLut() {
        val luts = ToneLutBuilder.build(EditParams())
        for (i in 0..255) {
            assertEquals(i, luts.r[i])
            assertEquals(i, luts.g[i])
            assertEquals(i, luts.b[i])
        }
    }

    @Test
    fun positiveExposureBrightens() {
        val luts = ToneLutBuilder.build(EditParams(adjustments = Adjustments(exposure = 50f)))
        // +50 → +1 EV，128 应接近 255（翻倍并截断）
        assertEquals(255, luts.g[128])
        assertTrue(luts.g[64] > 64)
    }

    @Test
    fun negativeExposureDarkens() {
        val luts = ToneLutBuilder.build(EditParams(adjustments = Adjustments(exposure = -50f)))
        assertEquals(64, luts.g[128])
        assertTrue(luts.g[200] < 200)
    }

    @Test
    fun contrastPushesAroundMidGray() {
        val luts = ToneLutBuilder.build(EditParams(adjustments = Adjustments(contrast = 50f)))
        assertTrue(luts.g[64] < 64)
        assertTrue(luts.g[192] > 192)
        // 中灰基本不动
        assertEquals(128, luts.g[128])
    }

    @Test
    fun highlightsOnlyAffectBrightRange() {
        val luts = ToneLutBuilder.build(EditParams(adjustments = Adjustments(highlights = -100f)))
        assertTrue("高光应被压暗", luts.g[220] < 220)
        assertTrue("高光被压暗后不应影响很暗的区域太多", luts.g[20] <= 20)
    }

    @Test
    fun shadowsLiftDarkRange() {
        val luts = ToneLutBuilder.build(EditParams(adjustments = Adjustments(shadows = 100f)))
        assertTrue("阴影应被提亮", luts.g[30] > 30)
        assertTrue("提亮幅度应明显", luts.g[30] > 45)
        assertTrue("不应把纯黑抬成灰", luts.g[0] <= 1)
    }

    @Test
    fun whitesAndBlacksWorkAtExtremes() {
        val whiteLut = ToneLutBuilder.build(EditParams(adjustments = Adjustments(whites = -100f)))
        assertTrue(whiteLut.g[250] < 250)
        val blackLut = ToneLutBuilder.build(EditParams(adjustments = Adjustments(blacks = -100f)))
        assertTrue(blackLut.g[25] < 25)
    }

    @Test
    fun temperatureShiftsRedAndBlueOppositely() {
        val luts = ToneLutBuilder.build(EditParams(adjustments = Adjustments(temperature = 100f)))
        assertTrue("暖色温应提升红", luts.r[128] > 128)
        assertTrue("暖色温应压低蓝", luts.b[128] < 128)
        assertEquals("绿通道不受色温影响", 128, luts.g[128])
    }

    @Test
    fun tintShiftsMagentaAndGreenOppositely() {
        val luts = ToneLutBuilder.build(EditParams(adjustments = Adjustments(tint = 100f)))
        assertTrue(luts.r[128] > 128)
        assertTrue(luts.b[128] > 128)
        assertTrue("品红方向应压低绿", luts.g[128] < 128)
    }

    @Test
    fun masterCurveAppliesToAllChannels() {
        val curve = ToneCurve(
            master = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.3f), CurvePoint(1f, 1f))
        )
        val luts = ToneLutBuilder.build(EditParams(toneCurve = curve))
        assertEquals(luts.r[128], luts.g[128])
        assertEquals(luts.g[128], luts.b[128])
        assertTrue(luts.g[128] < 100)
    }

    @Test
    fun channelCurveOnlyAffectsItsChannel() {
        val curve = ToneCurve().withPoints(
            CurveChannel.RED,
            listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.75f), CurvePoint(1f, 1f))
        )
        val luts = ToneLutBuilder.build(EditParams(toneCurve = curve))
        assertTrue(luts.r[128] > 150)
        assertEquals(128, luts.g[128])
        assertEquals(128, luts.b[128])
    }

    @Test
    fun allLutsStayMonotonicForReasonableParams() {
        val adj = Adjustments(
            brightness = 12f, exposure = 18f, contrast = 22f, highlights = -35f,
            shadows = 28f, whites = 10f, blacks = -15f, temperature = 22f,
            tint = -18f, vibrance = 20f, saturation = 15f, grain = 25f, vignette = 30f
        )
        val curve = ToneCurve(
            master = listOf(CurvePoint(0f, 0.03f), CurvePoint(0.4f, 0.35f), CurvePoint(1f, 0.97f))
        )
        val luts = ToneLutBuilder.build(EditParams(adjustments = adj, toneCurve = curve))
        for (channel in listOf(luts.r, luts.g, luts.b)) {
            for (i in 0 until 255) {
                assertTrue("LUT 必须单调：i=$i", channel[i + 1] >= channel[i])
                assertTrue(channel[i] in 0..255)
            }
        }
    }
}
