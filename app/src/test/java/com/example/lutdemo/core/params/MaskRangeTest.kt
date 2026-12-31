package com.example.lutdemo.core.params

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskRangeTest {

    @Test
    fun `颜色范围按色相与容差选取`() {
        val blue = MaskRange(kind = RangeKind.COLOR, hue = 220f, hueTolerance = 30f, minSaturation = 0.1f)
        assertTrue(RangeMath.weight(blue, 0.1f, 0.2f, 0.9f, 0f) > 0.8f)
        assertEquals(0f, RangeMath.weight(blue, 0.9f, 0.2f, 0.1f, 0f), 1e-4f)
        assertEquals(0f, RangeMath.weight(blue, 0.5f, 0.5f, 0.5f, 0f), 1e-4f) // 灰色无饱和
    }

    @Test
    fun `亮度范围与上下限`() {
        val luma = MaskRange(kind = RangeKind.LUMA, lumaMin = 0.3f, lumaMax = 0.7f)
        assertEquals(1f, RangeMath.weight(luma, 0.5f, 0.5f, 0.5f), 1e-4f)
        assertEquals(0f, RangeMath.weight(luma, 1f, 1f, 1f), 1e-4f)
        assertEquals(0f, RangeMath.weight(luma, 0f, 0f, 0f), 1e-4f)
        assertFalse(MaskRange(kind = RangeKind.LUMA, lumaMin = 0.8f, lumaMax = 0.2f).isValid)
    }

    @Test
    fun `分割范围需要有效路径并透传权重`() {
        assertFalse(MaskRange(kind = RangeKind.SEGMENT).isValid)
        val seg = MaskRange(kind = RangeKind.SEGMENT, segmentPath = "/tmp/mask.png")
        assertTrue(seg.isValid)
        assertEquals(0.7f, RangeMath.weight(seg, 0f, 0f, 0f, 0.7f), 1e-4f)
    }

    @Test
    fun `布尔组合三种模式`() {
        assertEquals(1f, RangeMath.combine(0.6f, 0.7f, MaskCombine.ADD), 1e-4f)
        assertEquals(0f, RangeMath.combine(0.3f, 0.7f, MaskCombine.SUBTRACT), 1e-4f)
        assertEquals(0.3f, RangeMath.combine(0.3f, 0.7f, MaskCombine.INTERSECT), 1e-4f)
        assertEquals(0.4f, RangeMath.combine(0.9f, 0.5f, MaskCombine.SUBTRACT), 1e-4f)
    }

    @Test
    fun `范围蒙版字段带默认值不影响旧预设`() {
        val mask = LocalMask()
        assertEquals(MaskCombine.ADD, mask.combine)
        assertEquals(null, mask.range)
        assertTrue(mask.hasArea)
    }
}
