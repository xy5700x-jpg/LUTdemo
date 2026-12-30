package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.LocalAdjustments
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMaskApplierTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun red(p: Int) = (p shr 16) and 0xFF
    private fun green(p: Int) = (p shr 8) and 0xFF
    private fun blue(p: Int) = p and 0xFF

    private fun image(value: Int, size: Int = 20) = IntArray(size * size) { argb(value, value, value) }

    @Test
    fun noEffectiveMaskReturnsNull() {
        assertNull(LocalMaskApplier.prepare(emptyList()))
        assertNull(LocalMaskApplier.prepare(listOf(LocalMask(type = MaskType.LINEAR, adjustments = LocalAdjustments(exposure = 30f), enabled = false))))
        assertNull(LocalMaskApplier.prepare(listOf(LocalMask(type = MaskType.LINEAR, adjustments = LocalAdjustments(exposure = 0f)))))
        // 画笔没有笔触 → 不生效
        assertNull(LocalMaskApplier.prepare(listOf(LocalMask(type = MaskType.BRUSH, adjustments = LocalAdjustments(exposure = 30f)))))
    }

    @Test
    fun linearMaskBrightensOnlyMaskedSide() {
        val mask = LocalMask(
            type = MaskType.LINEAR, angle = 0f, position = 0.5f, feather = 0.2f,
            adjustments = LocalAdjustments(exposure = 60f)
        )
        val prepared = LocalMaskApplier.prepare(listOf(mask))
        assertNotNull(prepared)
        val pixels = image(100)
        LocalMaskApplier.apply(pixels, width = 20, rows = 20, yOffset = 0, fullHeight = 20, prepared = prepared!!)
        val left = pixels[10 * 20 + 0]
        val right = pixels[10 * 20 + 19]
        assertTrue("左侧应被提亮：${red(left)}", red(left) > 120)
        assertEquals("右侧应保持不变", 100, red(right))
        assertEquals("中性灰应保持灰色", red(left), green(left))
    }

    @Test
    fun radialMaskRespectsGlobalRowOffset() {
        val mask = LocalMask(
            type = MaskType.RADIAL, centerU = 0.5f, centerV = 0.5f,
            radiusU = 0.25f, radiusV = 0.25f, feather = 0.2f,
            adjustments = LocalAdjustments(exposure = 80f)
        )
        val prepared = LocalMaskApplier.prepare(listOf(mask))!!
        val pixels = image(90, 20)
        // 只处理下半幅（yOffset=10），中心在 y=10 处 → 应被提亮
        LocalMaskApplier.apply(
            pixels, width = 20, rows = 10, yOffset = 10, fullHeight = 20,
            prepared = prepared, count = 20 * 10
        )
        val centerRowTop = pixels[(10 - 10) * 20 + 10]
        assertTrue("中心所在行应被提亮：${red(centerRowTop)}", red(centerRowTop) > 90)
    }

    @Test
    fun maskOnlyProcessesFirstCountPixels() {
        val mask = LocalMask(
            type = MaskType.RADIAL, centerU = 0.5f, centerV = 0.5f,
            radiusU = 0.5f, radiusV = 0.5f, feather = 0.5f,
            adjustments = LocalAdjustments(saturation = -100f)
        )
        val prepared = LocalMaskApplier.prepare(listOf(mask))!!
        val original = argb(200, 50, 20)
        val pixels = IntArray(100) { original }
        LocalMaskApplier.apply(pixels, width = 10, rows = 10, yOffset = 0, fullHeight = 10, prepared = prepared, count = 10)
        for (i in 10 until 100) assertEquals(original, pixels[i])
    }

    @Test
    fun saturationMaskDesaturatesMaskedArea() {
        val mask = LocalMask(
            type = MaskType.RADIAL, centerU = 0.5f, centerV = 0.5f,
            radiusU = 0.4f, radiusV = 0.4f, feather = 0.1f,
            adjustments = LocalAdjustments(saturation = -100f)
        )
        val prepared = LocalMaskApplier.prepare(listOf(mask))!!
        val pixels = IntArray(20 * 20) { argb(200, 50, 20) }
        LocalMaskApplier.apply(pixels, width = 20, rows = 20, yOffset = 0, fullHeight = 20, prepared = prepared)
        val center = pixels[10 * 20 + 10]
        assertEquals("中心应完全变灰", red(center), green(center))
        assertEquals(green(center), blue(center))
        val corner = pixels[0]
        assertEquals("角落应保持饱和", argb(200, 50, 20), corner)
    }

    @Test
    fun overlappingMasksApplySequentially() {
        val first = LocalMask(
            type = MaskType.LINEAR, angle = 0f, position = 0.6f, feather = 0.5f,
            adjustments = LocalAdjustments(exposure = 30f)
        )
        val second = LocalMask(
            id = 2,
            type = MaskType.LINEAR, angle = 0f, position = 0.6f, feather = 0.5f,
            adjustments = LocalAdjustments(exposure = 30f)
        )
        val once = image(80)
        val twice = image(80)
        LocalMaskApplier.apply(once, 20, 20, 0, 20, LocalMaskApplier.prepare(listOf(first))!!)
        LocalMaskApplier.apply(twice, 20, 20, 0, 20, LocalMaskApplier.prepare(listOf(first, second))!!)
        assertTrue(red(twice[10 * 20 + 2]) > red(once[10 * 20 + 2]))
    }
}
