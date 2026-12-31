package com.example.lutdemo.core.adjust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoToneTest {

    private fun solid(width: Int, height: Int, r: Int, g: Int, b: Int): IntArray {
        val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        return IntArray(width * height) { argb }
    }

    /** 生成竖直亮度渐变（0 到 maxV） */
    private fun gradient(width: Int, height: Int, maxV: Int): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val v = (y.toFloat() / (height - 1) * maxV).toInt().coerceIn(0, 255)
            out[y * width + width / 2] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            for (x in 0 until width) out[y * width + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return out
    }

    @Test
    fun darkImageGetsPositiveExposure() {
        // 整体偏暗（中位亮度 ≈ 0.1），应该给出正向曝光
        val pixels = gradient(64, 64, 60)
        val s = AutoTone.analyze(pixels)
        assertTrue("偏暗画面应有正向曝光，实际 ${s.exposure}", s.exposure > 20f)
        assertTrue("曝光不应超过 +2EV", s.exposure <= 100f)
    }

    @Test
    fun brightImageGetsNegativeExposure() {
        val pixels = gradient(64, 64, 255).map { px ->
            val v = 200 + ((px shr 16) and 0xFF) / 5
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }.toIntArray()
        val s = AutoTone.analyze(pixels)
        assertTrue("过曝画面应有负向曝光，实际 ${s.exposure}", s.exposure < -10f)
    }

    @Test
    fun balancedMidGrayNeedsLittleChange() {
        val pixels = solid(32, 32, 128, 128, 128)
        val s = AutoTone.analyze(pixels)
        assertTrue("均衡中灰应接近不变，实际曝光 ${s.exposure}", kotlin.math.abs(s.exposure) < 15f)
        assertTrue("对比不应大幅变化，实际 ${s.contrast}", kotlin.math.abs(s.contrast) < 20f)
    }

    @Test
    fun warmCastGivesCoolingTemperature() {
        // 严重偏暖（R 远大于 B），自动白平衡应给出负色温补偿
        val pixels = solid(32, 32, 220, 160, 90)
        val s = AutoTone.analyze(pixels)
        assertTrue("暖色偏移应给负色温，实际 ${s.temperature}", s.temperature < 0f)
    }

    @Test
    fun crushedBlacksGetBlackLift() {
        // 纯黑 + 中灰混合：黑位贴死，blacks 应正向提升
        val pixels = IntArray(64 * 64) { i ->
            if (i % 3 == 0) (0xFF shl 24) else (0xFF shl 24) or (140 shl 16) or (140 shl 8) or 140
        }
        val s = AutoTone.analyze(pixels)
        assertTrue("黑位贴死时 blacks 应提升，实际 ${s.blacks}", s.blacks > 0f)
    }

    @Test
    fun emptyInputIsNeutral() {
        val s = AutoTone.analyze(IntArray(0))
        assertEquals(AutoTone.NEUTRAL, s)
    }

    @Test
    fun isSmallDetectsTinyChange() {
        assertTrue(AutoTone.isSmall(AutoTone.Suggestion(exposure = 1f, contrast = 2f)))
        assertTrue(!AutoTone.isSmall(AutoTone.Suggestion(exposure = 30f)))
    }
}
