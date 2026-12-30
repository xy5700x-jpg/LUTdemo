package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.HealSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealProcessorTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun red(p: Int) = (p shr 16) and 0xFF

    @Test
    fun spotCopiesSourcePatchIntoDefect() {
        // 左半 200 亮、右半 20 暗；用 20 区域修复 200 区域的中间 2 个像素
        val w = 20
        val h = 20
        val pixels = IntArray(w * h) { i ->
            if (i % w < 10) argb(200, 200, 200) else argb(20, 20, 20)
        }
        // 污点在 (5,10)，源在 (15,10)（右侧暗区），半径 30% 短边 = 6px
        val spot = HealSpot(
            u = 5f / w, v = 10f / h,
            sourceU = 15f / w, sourceV = 10f / h,
            radiusPercent = 30f, feather = 0.1f, strength = 1f
        )
        HealProcessor.apply(pixels, w, h, listOf(spot))
        val healed = pixels[10 * w + 5]
        assertEquals("中心应被源像素替换", 20, red(healed))
    }

    @Test
    fun outsideRadiusIsUntouched() {
        val w = 20
        val h = 20
        val pixels = IntArray(w * h) { argb(120, 120, 120) }
        val spot = HealSpot(
            u = 0.5f, v = 0.5f, sourceU = 0.5f, sourceV = 0.3f,
            radiusPercent = 10f, feather = 0.2f, strength = 1f
        )
        HealProcessor.apply(pixels, w, h, listOf(spot))
        // 角落远离半径 → 不变
        assertEquals(argb(120, 120, 120), pixels[0])
    }

    @Test
    fun zeroStrengthDoesNothing() {
        val w = 10
        val h = 10
        val pixels = IntArray(w * h) { if (it == 55) argb(255, 0, 0) else argb(0, 0, 0) }
        val before = pixels.copyOf()
        val spot = HealSpot(u = 0.5f, v = 0.5f, sourceU = 0.2f, sourceV = 0.2f, radiusPercent = 30f, strength = 0f)
        HealProcessor.apply(pixels, w, h, listOf(spot))
        assertEquals(before.toList(), pixels.toList())
    }

    @Test
    fun featherProducesPartialBlendNearEdge() {
        val w = 40
        val h = 40
        val pixels = IntArray(w * h) { argb(200, 200, 200) }
        // 源位置本身不是 0 而是 100：用另一个数组先改源区
        for (y in 0 until h) for (x in 20 until w) pixels[y * w + x] = argb(50, 50, 50)
        val spot = HealSpot(
            u = 0.5f, v = 0.5f, sourceU = 0.75f, sourceV = 0.5f,
            radiusPercent = 25f, feather = 1f, strength = 1f
        )
        HealProcessor.apply(pixels, w, h, listOf(spot))
        var partial = 0
        for (p in pixels) {
            val v = red(p)
            if (v in 51..199 && v != 50 && v != 200) partial++
        }
        assertTrue("羽化边缘应产生中间过渡值", partial > 0)
    }

    @Test
    fun multipleSpotsApplyInOrder() {
        val w = 30
        val h = 30
        val pixels = IntArray(w * h) { argb(180, 180, 180) }
        for (y in 0 until h) for (x in 20 until w) pixels[y * w + x] = argb(40, 40, 40)
        val spots = listOf(
            HealSpot(u = 5f / w, v = 15f / h, sourceU = 25f / w, sourceV = 15f / h, radiusPercent = 20f, feather = 0.2f),
            HealSpot(u = 8f / w, v = 15f / h, sourceU = 26f / w, sourceV = 15f / h, radiusPercent = 20f, feather = 0.2f)
        )
        HealProcessor.apply(pixels, w, h, spots)
        assertEquals(40, red(pixels[15 * w + 5]))
        assertEquals(40, red(pixels[15 * w + 8]))
    }
}
