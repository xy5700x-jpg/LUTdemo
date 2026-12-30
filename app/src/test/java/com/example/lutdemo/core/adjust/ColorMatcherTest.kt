package com.example.lutdemo.core.adjust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMatcherTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun fill(r: Int, g: Int, b: Int, n: Int = 100) = IntArray(n) { argb(r, g, b) }

    @Test
    fun statsComputesMeansAndSaturation() {
        val pixels = IntArray(4) { argb(200, 100, 50) }
        val stats = ColorMatcher.stats(pixels)
        assertNotNull(stats)
        assertEquals(200f, stats!!.meanR, 0.01f)
        assertEquals(100f, stats.meanG, 0.01f)
        assertEquals(50f, stats.meanB, 0.01f)
        // 饱和度 = (max-min)/max = 150/200 = 0.75
        assertEquals(0.75f, stats.saturation, 0.01f)
        assertTrue(stats.lumaStd < 0.01f)
    }

    @Test
    fun statsSkipsTransparentPixels() {
        val pixels = intArrayOf(argb(200, 200, 200), 0x00000000, argb(100, 100, 100))
        val stats = ColorMatcher.stats(pixels)
        assertNotNull(stats)
        assertEquals(150f, stats!!.meanR, 0.01f)
    }

    @Test
    fun statsReturnsNullForAllTransparent() {
        assertNull(ColorMatcher.stats(IntArray(4)))
    }

    @Test
    fun brighterReferenceSuggestsPositiveExposure() {
        val source = ColorMatcher.stats(fill(90, 90, 90))!!
        val reference = ColorMatcher.stats(fill(180, 180, 180))!!
        val suggestion = ColorMatcher.suggest(source, reference)
        assertTrue("参考图更亮，曝光应为正：${suggestion.exposure}", suggestion.exposure > 10f)
        assertEquals(0f, suggestion.temperature, 0.5f)
    }

    @Test
    fun darkerReferenceSuggestsNegativeExposure() {
        val source = ColorMatcher.stats(fill(180, 180, 180))!!
        val reference = ColorMatcher.stats(fill(90, 90, 90))!!
        val suggestion = ColorMatcher.suggest(source, reference)
        assertTrue("参考图更暗，曝光应为负：${suggestion.exposure}", suggestion.exposure < -10f)
    }

    @Test
    fun warmReferenceSuggestsWarmTemperature() {
        val source = ColorMatcher.stats(fill(128, 128, 128))!!
        val reference = ColorMatcher.stats(fill(180, 128, 80))!!
        val suggestion = ColorMatcher.suggest(source, reference)
        assertTrue("参考图偏暖，色温应为正：${suggestion.temperature}", suggestion.temperature > 10f)
    }

    @Test
    fun saturatedReferenceSuggestsPositiveSaturation() {
        val source = ColorMatcher.stats(fill(128, 128, 128))!!
        val reference = ColorMatcher.stats(fill(200, 100, 100))!!
        val suggestion = ColorMatcher.suggest(source, reference)
        assertTrue("参考图更艳，饱和度应为正：${suggestion.saturation}", suggestion.saturation > 10f)
    }

    @Test
    fun highContrastReferenceSuggestsPositiveContrast() {
        val flat = fill(128, 128, 128)
        val mix = IntArray(100) { if (it % 2 == 0) argb(30, 30, 30) else argb(230, 230, 230) }
        val flatStats = ColorMatcher.stats(flat)!!
        val mixStats = ColorMatcher.stats(mix)!!
        val suggestion = ColorMatcher.suggest(flatStats, mixStats)
        assertTrue("参考图反差更大，对比度应为正：${suggestion.contrast}", suggestion.contrast > 10f)
    }

    @Test
    fun suggestionAlwaysClampedToValidRange() {
        val extremeSource = ColorMatcher.stats(IntArray(50) { argb(1, 1, 1) })!!
        val extremeRef = ColorMatcher.stats(IntArray(50) { argb(255, 20, 255) })!!
        val s = ColorMatcher.suggest(extremeSource, extremeRef)
        listOf(s.exposure, s.temperature, s.tint, s.contrast, s.saturation).forEach { v ->
            assertTrue("参数越界：$v", v in -100f..100f)
        }
    }

    @Test
    fun identicalStatsAreClose() {
        val stats = ColorMatcher.stats(fill(120, 130, 140))!!
        assertTrue(ColorMatcher.isClose(stats, stats))
        val warm = ColorMatcher.stats(fill(200, 80, 40))!!
        assertFalse(ColorMatcher.isClose(stats, warm))
    }
}
