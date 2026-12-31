package com.example.lutdemo.core.segment

import com.example.lutdemo.core.params.SegmentClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeuristicSegmenterTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** 上半蓝天、下半绿地的 32×32 图 */
    private fun skyScene(): IntArray {
        val w = 32; val h = 32
        return IntArray(w * h) { i ->
            if (i / w < h / 2) argb(120, 170, 235) else argb(80, 120, 70)
        }
    }

    @Test
    fun `天空分割命中上部且避开地面`() {
        val w = 32; val h = 32
        val r = HeuristicSegmenter.segment(skyScene(), w, h, SegmentClass.SKY)
        assertEquals(w * h, r.weights.size)
        var top = 0f; var bottom = 0f
        for (y in 0 until h) for (x in 0 until w) {
            val v = r.weights[y * w + x]
            if (y < h / 2) top += v else bottom += v
        }
        assertTrue("天空应主要在上半部", top > bottom * 3)
        assertTrue(r.confidence > 0f)
    }

    @Test
    fun `主体与背景互补`() {
        val px = skyScene()
        val fg = HeuristicSegmenter.segment(px, 32, 32, SegmentClass.FOREGROUND)
        val bg = HeuristicSegmenter.segment(px, 32, 32, SegmentClass.BACKGROUND)
        assertEquals(fg.weights.size, bg.weights.size)
        for (i in fg.weights.indices) {
            assertEquals(1f, fg.weights[i] + bg.weights[i], 0.02f) // 平滑前互补，平滑后近似
        }
    }

    @Test
    fun `空输入返回零置信度`() {
        val r = HeuristicSegmenter.segment(IntArray(0), 0, 0, SegmentClass.PERSON)
        assertEquals(0f, r.confidence, 1e-6f)
        assertEquals(1, r.weights.size)
    }

    @Test
    fun `盒式平滑保持边界且权重归一`() {
        val px = skyScene()
        val blurred = HeuristicSegmenter.boxBlur(FloatArray(32 * 32) { if (it < 512) 1f else 0f }, 32, 32, 2)
        assertEquals(32 * 32, blurred.size)
        assertTrue(blurred.all { it in 0f..1f })
        assertTrue(blurred[15 * 32 + 16] < 1f) // 边界被柔化
    }
}
