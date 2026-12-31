package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.BrushStamp
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 蒙版密度 / 画笔擦除 / 笔触硬度测试 */
class MaskEnhanceTest {

    private fun brushMask(
        stamps: List<BrushStamp> = listOf(BrushStamp(u = 0.5f, v = 0.5f, radius = 0.2f)),
        erase: List<BrushStamp> = emptyList(),
        density: Float = 1f
    ) = LocalMask(type = MaskType.BRUSH, stamps = stamps, eraseStamps = erase, density = density)

    @Test
    fun densityScalesWeight() {
        val mask = brushMask(density = 0.5f)
        val w = MaskMath.weight(mask, 50, 50, 100, 100)
        assertEquals("密度 0.5 应把中心权重减半，实际 $w", 0.5f, w, 0.02f)
    }

    @Test
    fun eraseStampRemovesPaintedArea() {
        val mask = brushMask(
            stamps = listOf(BrushStamp(u = 0.5f, v = 0.5f, radius = 0.3f)),
            erase = listOf(BrushStamp(u = 0.5f, v = 0.5f, radius = 0.1f))
        )
        // 中心被完全擦除
        val center = MaskMath.weight(mask, 50, 50, 100, 100)
        assertEquals("中心应被擦除，实际 $center", 0f, center, 0.01f)
        // 擦除范围之外仍保留（半径 0.3 边缘内侧）
        val ring = MaskMath.weight(mask, 70, 50, 100, 100)
        assertTrue("擦除范围外应有权重，实际 $ring", ring > 0.1f)
    }

    @Test
    fun hardnessChangesEdgeProfile() {
        val soft = brushMask(stamps = listOf(BrushStamp(u = 0.5f, v = 0.5f, radius = 0.3f, hardness = 0.1f)))
        val hard = brushMask(stamps = listOf(BrushStamp(u = 0.5f, v = 0.5f, radius = 0.3f, hardness = 0.95f)))
        // 在半径 80% 处：硬边笔刷仍接近满强度，软边笔刷已明显衰减
        val softW = MaskMath.weight(soft, 74, 50, 100, 100)
        val hardW = MaskMath.weight(hard, 74, 50, 100, 100)
        assertTrue("硬边笔刷边缘应更硬，soft=$softW hard=$hardW", hardW > softW + 0.3f)
    }

    @Test
    fun defaultHardnessMatchesLegacy() {
        // 不传 hardness 时（0.55）与旧版行为一致
        val mask = brushMask(stamps = listOf(BrushStamp(u = 0.5f, v = 0.5f, radius = 0.2f)))
        val w = MaskMath.weight(mask, 50, 50, 100, 100)
        assertEquals(1f, w, 0.001f)
    }
}
