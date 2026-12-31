package com.example.lutdemo.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSceneAdvisorTest {

    /** 16×16 纯色小图 */
    private fun solid(argb: Int): Pair<IntArray, Int> = IntArray(256) { argb } to 16

    private fun statsOf(argb: Int): AiImageStats {
        val (pixels, size) = solid(argb)
        return LocalSceneAdvisor.stats(pixels, size, size, 1)
    }

    private fun suggest(argb: Int): AiResult = LocalSceneAdvisor.suggest(statsOf(argb))

    @Test
    fun `统计结果落在合法范围且样本数正确`() {
        val s = statsOf(0xFF806040.toInt())
        assertEquals(256, s.samples)
        assertTrue(s.meanLuma in 0f..1f)
        assertTrue(s.meanSaturation in 0f..1f)
        assertTrue(s.warmth in -1f..1f)
        assertTrue(s.p95 >= s.p05)
        assertTrue(s.stdLuma >= 0f)
        assertTrue(s.dynamicRange in 0f..1f)
    }

    @Test
    fun `空输入返回默认统计`() {
        val s = LocalSceneAdvisor.stats(IntArray(0), 0, 0)
        assertEquals(0, s.samples)
        assertEquals(0.5f, s.meanLuma, 1e-4f)
    }

    @Test
    fun `暗光夜景给出夜景方案且离线标记`() {
        val r = suggest(0xFF101010.toInt())
        assertTrue(r.offline)
        assertEquals("local", r.model)
        assertEquals(1, r.variants.size)
        assertEquals("夜景暗光", r.variants[0].scene)
        assertEquals("cinestill_800t", r.variants[0].lutId)
        assertTrue(r.critique.contains("离线顾问"))
    }

    @Test
    fun `蓝天海边给出蓝色混色建议`() {
        val r = suggest(0xFF3060D0.toInt())
        assertEquals("蓝天海边", r.variants[0].scene)
        assertTrue(r.variants[0].hsl.blue.saturation > 0f)
    }

    @Test
    fun `暖肤色画面判定为人像`() {
        assertEquals("暖光人像", suggest(0xFFD8A880.toInt()).variants[0].scene)
    }

    @Test
    fun `高亮画面判定为高调雪景`() {
        assertEquals("高调雪景", suggest(0xFFF2F2F2.toInt()).variants[0].scene)
    }

    @Test
    fun `低动态范围判定灰雾并给去雾`() {
        val s = AiImageStats(meanLuma = 0.5f, p05 = 0.35f, p95 = 0.65f)
        val v = LocalSceneAdvisor.suggest(s).variants[0]
        assertEquals("灰雾逆光", v.scene)
        assertTrue(v.detail.dehaze > 0f)
    }

    @Test
    fun `离线建议参数保持保守 不会炸掉画面`() {
        val colors = listOf(
            0xFF101010.toInt(), 0xFFF2F2F2.toInt(), 0xFF3060D0.toInt(),
            0xFF30C040.toInt(), 0xFFD8A880.toInt(), 0xFFE06030.toInt()
        )
        colors.forEach { color ->
            val v = suggest(color).variants[0]
            val a = v.adjustments
            assertTrue("曝光越界 $color", a.exposure in -18f..18f)
            assertTrue("对比越界 $color", a.contrast in 0f..22f)
            assertTrue("阴影越界 $color", a.shadows in 0f..20f)
            assertTrue("高光越界 $color", a.highlights in -22f..0f)
            assertTrue("自然饱和越界 $color", a.vibrance in -8f..16f)
            assertTrue("色温越界 $color", a.temperature in -12f..12f)
            assertTrue("去雾越界 $color", v.detail.dehaze in 0f..12f)
            assertTrue("LUT 强度越界", v.lutStrength in 0f..1f)
            assertTrue("置信度越界", v.confidence in 0f..1f)
        }
    }

    @Test
    fun `便捷入口与分步调用结果一致`() {
        val (pixels, size) = solid(0xFF3060D0.toInt())
        val a = LocalSceneAdvisor.analyze(pixels, size, size, 1)
        val b = LocalSceneAdvisor.suggest(LocalSceneAdvisor.stats(pixels, size, size, 1))
        assertEquals(a.variants[0].scene, b.variants[0].scene)
        assertEquals(a.variants[0].adjustments, b.variants[0].adjustments)
    }
}
