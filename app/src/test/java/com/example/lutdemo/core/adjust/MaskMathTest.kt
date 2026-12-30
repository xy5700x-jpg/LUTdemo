package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.BrushStamp
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskMathTest {

    @Test
    fun linearMaskFullOnLeftZeroOnRight() {
        val mask = LocalMask(type = MaskType.LINEAR, angle = 0f, position = 0.5f, feather = 0.2f)
        val left = MaskMath.weight(mask, 0, 50, 100, 100)
        val right = MaskMath.weight(mask, 99, 50, 100, 100)
        val center = MaskMath.weight(mask, 50, 50, 100, 100)
        assertTrue("左侧应满权重，实际 $left", left > 0.99f)
        assertTrue("右侧应为 0，实际 $right", right < 0.01f)
        assertEquals("中心应处于半强度", 0.5f, center, 0.05f)
    }

    @Test
    fun linearMaskAngleRotatesDirection() {
        val mask = LocalMask(type = MaskType.LINEAR, angle = 90f, position = 0.5f, feather = 0.2f)
        // 90° 时渐变沿纵向：上满下零
        val top = MaskMath.weight(mask, 50, 0, 100, 100)
        val bottom = MaskMath.weight(mask, 50, 99, 100, 100)
        assertTrue(top > 0.99f)
        assertTrue(bottom < 0.01f)
    }

    @Test
    fun radialMaskPeakAtCenterAndFadesOut() {
        val mask = LocalMask(
            type = MaskType.RADIAL,
            centerU = 0.5f, centerV = 0.5f,
            radiusU = 0.2f, radiusV = 0.2f, feather = 0.3f
        )
        val center = MaskMath.weight(mask, 50, 50, 100, 100)
        val edge = MaskMath.weight(mask, 90, 90, 100, 100)
        assertEquals(1f, center, 0.01f)
        assertEquals(0f, edge, 0.01f)
    }

    @Test
    fun radialInvertFlipsWeight() {
        val base = LocalMask(
            type = MaskType.RADIAL, radiusU = 0.2f, radiusV = 0.2f, feather = 0.3f
        )
        val invert = base.copy(invert = true)
        val centerNormal = MaskMath.weight(base, 50, 50, 100, 100)
        val centerInvert = MaskMath.weight(invert, 50, 50, 100, 100)
        assertEquals(1f - centerNormal, centerInvert, 0.01f)
    }

    @Test
    fun brushWeightOnlyAroundStamps() {
        val mask = LocalMask(
            type = MaskType.BRUSH,
            stamps = listOf(BrushStamp(u = 0.25f, v = 0.25f, radius = 0.1f, strength = 1f))
        )
        val inside = MaskMath.weight(mask, 25, 25, 100, 100)
        val outside = MaskMath.weight(mask, 80, 80, 100, 100)
        assertEquals(1f, inside, 0.01f)
        assertEquals(0f, outside, 0.01f)
    }

    @Test
    fun brushTakesMaxOfOverlappingStamps() {
        val mask = LocalMask(
            type = MaskType.BRUSH,
            stamps = listOf(
                BrushStamp(u = 0.25f, v = 0.25f, radius = 0.15f, strength = 0.4f),
                BrushStamp(u = 0.25f, v = 0.25f, radius = 0.15f, strength = 1f)
            )
        )
        assertEquals(1f, MaskMath.weight(mask, 25, 25, 100, 100), 0.01f)
    }

    @Test
    fun brushMaskWithoutStampsHasNoArea() {
        val mask = LocalMask(type = MaskType.BRUSH)
        assertTrue(!mask.hasArea)
    }
}
