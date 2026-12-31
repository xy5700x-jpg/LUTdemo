package com.example.lutdemo.core.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorTemperatureTest {

    @Test
    fun neutralGainsGiveDaylight() {
        // R=G=B 表示白点就在 sRGB D65 → 应接近 6500K
        val k = ColorTemperature.fromGains(1f, 1f, 1f)
        assertTrue("中性增益应接近 6500K，实际 $k", k != null && k in 6000..7200)
    }

    @Test
    fun warmLightNeedsHigherGainOnBlue() {
        // 钨丝灯：R 增益低、B 增益高 → 场景偏暖 → 色温应明显低于日光
        val warm = ColorTemperature.fromGains(1.2f, 1f, 2.4f)
        val day = ColorTemperature.fromGains(1f, 1f, 1f)
        assertTrue(warm != null && day != null)
        assertTrue("暖光源色温应更低，实际 $warm vs $day", warm!! < day!! - 1000)
        assertTrue("暖光估算应在合理区间，实际 $warm", warm in 2500..6000)
    }

    @Test
    fun invalidGainsReturnNull() {
        assertNull(ColorTemperature.fromGains(0f, 1f, 1f))
        assertNull(ColorTemperature.fromGains(-1f, 1f, 1f))
    }

    @Test
    fun resultIsClamped() {
        val k = ColorTemperature.fromGains(0.05f, 1f, 8f)
        assertTrue(k != null && k in 1500..15000)
    }
}
