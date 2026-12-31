package com.example.lutdemo.core.params

import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「调整概览」汇总逻辑单测 */
class EditSummaryTest {

    @Test
    fun `默认参数概览为空`() {
        val s = EditSummary.of(EditParams())
        assertTrue(s.isEmpty)
        assertEquals(0, s.changedCount)
    }

    @Test
    fun `曝光改动按 EV 显示且带方向`() {
        val p = EditParams(adjustments = Adjustments(exposure = 50f))
        val s = EditSummary.of(p)
        assertEquals(1, s.changedCount)
        assertTrue(s.items[0].detail.contains("EV"))
        assertTrue(s.items[0].detail.contains("+"))
    }

    @Test
    fun `多项基础调色逐项列出`() {
        val p = EditParams(
            adjustments = Adjustments(contrast = 20f, shadows = -15f, saturation = 10f)
        )
        val s = EditSummary.of(p)
        assertEquals(3, s.changedCount)
        assertTrue(s.items.any { it.detail.startsWith("对比度") })
        assertTrue(s.items.any { it.detail.startsWith("阴影") && it.detail.contains("-") })
    }

    @Test
    fun `LUT 强度为 0 不计入`() {
        val zero = EditParams(lutPath = "/a/b.cube", lutStrength = 0f)
        assertTrue(EditSummary.of(zero).isEmpty)
        val on = EditParams(lutPath = "/a/b.cube", lutStrength = 0.8f)
        val s = EditSummary.of(on)
        assertEquals(1, s.changedCount)
        assertTrue(s.items[0].detail.contains("b.cube"))
        assertTrue(s.items[0].detail.contains("80%"))
    }

    @Test
    fun `空文字自定义水印不计入`() {
        val blank = EditParams(watermark = WatermarkConfig(mode = WatermarkMode.CUSTOM, text = "  "))
        assertTrue(EditSummary.of(blank).isEmpty)
        val named = EditParams(watermark = WatermarkConfig(mode = WatermarkMode.CUSTOM, text = "© me"))
        assertEquals(1, EditSummary.of(named).changedCount)
    }

    @Test
    fun `画框与修复点计入`() {
        val p = EditParams(
            frame = FrameConfig(enabled = true),
            healSpots = listOf(HealSpot(), HealSpot())
        )
        val s = EditSummary.of(p)
        assertTrue(s.items.any { it.category == "画框" })
        assertTrue(s.items.any { it.category == "修复" && it.detail.contains("2") })
    }

    @Test
    fun `暗角与颗粒归入对应分组`() {
        val p = EditParams(adjustments = Adjustments(vignette = 30f, grain = 20f))
        val s = EditSummary.of(p)
        assertTrue(s.items.any { it.category == "效果" })
        assertTrue(s.items.any { it.category == "胶片" })
    }

    @Test
    fun `负值不带正号`() {
        val p = EditParams(adjustments = Adjustments(contrast = -25f))
        val detail = EditSummary.of(p).items[0].detail
        assertFalse(detail.contains("+"))
        assertTrue(detail.contains("-25"))
    }
}