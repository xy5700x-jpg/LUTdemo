package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 白平衡吸管测试：取样颜色 → 建议参数 → 套用后应变回中性。
 */
class WhiteBalancePickerTest {

    @Test
    fun neutralGraySuggestsZero() {
        val s = WhiteBalancePicker.suggest(128f, 128f, 128f)
        assertEquals(0f, s.temperature, 0.5f)
        assertEquals(0f, s.tint, 0.5f)
    }

    @Test
    fun bluishCastSuggestsWarming() {
        val s = WhiteBalancePicker.suggest(100f, 130f, 160f)
        assertTrue("偏蓝画面应建议暖色温", s.temperature > 0f)
        assertEquals(0f, s.tint, 1f)
    }

    @Test
    fun greenishCastSuggestsMagentaTint() {
        val s = WhiteBalancePicker.suggest(110f, 150f, 110f)
        assertTrue("偏绿画面应建议正值（偏品红）色调", s.tint > 0f)
        assertEquals(0f, s.temperature, 1f)
    }

    @Test
    fun suggestionNeutralizesSampleThroughWhiteBalanceModel() {
        val samples = listOf(
            Triple(100f, 128f, 160f),
            Triple(140f, 120f, 95f),
            Triple(110f, 150f, 110f),
            Triple(90f, 90f, 130f)
        )
        for ((r, g, b) in samples) {
            val s = WhiteBalancePicker.suggest(r, g, b)
            val adj = Adjustments(temperature = s.temperature, tint = s.tint)
            val r2 = r / 255f + ToneLutBuilder.whiteBalanceOffset(0, adj)
            val g2 = g / 255f + ToneLutBuilder.whiteBalanceOffset(1, adj)
            val b2 = b / 255f + ToneLutBuilder.whiteBalanceOffset(2, adj)
            assertTrue("R 与 B 应被拉齐：$r2 vs $b2 (sample=$r,$g,$b)", abs(r2 - b2) < 0.02f)
            val mid = (r2 + b2) / 2f
            assertTrue("G 应与 R/B 均值拉齐：$mid vs $g2 (sample=$r,$g,$b)", abs(mid - g2) < 0.03f)
            assertTrue("参数必须在 -100..100", s.temperature in -100f..100f && s.tint in -100f..100f)
        }
    }

    @Test
    fun extremeSamplesClampToRange() {
        val s1 = WhiteBalancePicker.suggest(0f, 128f, 255f)
        assertTrue(s1.temperature in -100f..100f)
        val s2 = WhiteBalancePicker.suggest(255f, 0f, 255f)
        assertTrue(s2.tint in -100f..100f)
    }

    @Test
    fun allZeroSampleIsSafe() {
        val s = WhiteBalancePicker.suggest(0f, 0f, 0f)
        assertEquals(0f, s.temperature, 0f)
        assertEquals(0f, s.tint, 0f)
    }
}
