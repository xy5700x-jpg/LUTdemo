package com.example.lutdemo.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 直方图统计测试。
 */
class HistogramTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun countsChannelsAndLuminance() {
        val pixels = intArrayOf(
            argb(255, 0, 0),   // 纯红
            argb(0, 0, 0),     // 黑
            argb(255, 255, 255) // 白
        )
        val h = Histogram.compute(pixels)
        // 红通道：0 出现 1 次（黑），255 出现 2 次（红、白）
        assertEquals(1, h.red[0])
        assertEquals(2, h.red[255])
        // 绿通道：0 出现 2 次（红、黑），255 出现 1 次（白）
        assertEquals(2, h.green[0])
        assertEquals(1, h.green[255])
        // 蓝通道：0 出现 2 次，255 出现 1 次
        assertEquals(2, h.blue[0])
        assertEquals(1, h.blue[255])
        // 亮度：黑 → 0，红 → 约 54，白 → 255
        assertEquals(1, h.luminance[0])
        assertEquals(1, h.luminance[255])
        assertEquals(1, h.luminance[(54 * 255) shr 8])
        assertEquals(2, h.max)
        assertEquals(3, h.red.sum() + h.red.count { false })
    }

    @Test
    fun stepSamplingSkipsPixels() {
        val pixels = IntArray(10) { argb(10, 200, 30) }
        val h = Histogram.compute(pixels, count = 10, step = 3)
        // 采样下标 0,3,6,9 → 共 4 个像素
        assertEquals(4, h.red[10])
        assertEquals(4, h.green[200])
        assertEquals(4, h.blue[30])
        assertEquals(4, h.max)
    }

    @Test
    fun countLimitsProcessedPixels() {
        val pixels = IntArray(8) { argb(50, 60, 70) }
        val h = Histogram.compute(pixels, count = 3, step = 1)
        assertEquals(3, h.red[50])
        assertEquals(3, h.max)
    }

    @Test
    fun emptyInputIsSafe() {
        val h = Histogram.compute(IntArray(0))
        assertEquals(1, h.max)
        assertEquals(0, h.red.sum())
    }
}
