package com.example.lutdemo.core.adjust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopeMonitorTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun `波形图按列与通道分箱`() {
        val w = 8; val h = 8
        val px = IntArray(w * h) { argb(255, 0, 0) }
        val wave = ScopeMonitor.waveform(px, w, h, 1, columns = 8, rows = 8)
        assertEquals(8, wave.columns)
        assertEquals(8, wave.rows)
        // 纯红：红通道顶行、绿蓝底行
        var red = 0; var green = 0
        for (i in wave.red.indices) { red += wave.red[i]; green += wave.green[i] }
        assertEquals(64, red)
        assertEquals(64, green)
        assertEquals(8, wave.red[0]) // 顶行第 0 列有 8 个像素
        assertEquals(8, wave.green[7 * 8]) // 底行第 0 列
        assertEquals(8, wave.max)
    }

    @Test
    fun `矢量示波器把中性色投到中心`() {
        val px = IntArray(100) { argb(128, 128, 128) }
        val vec = ScopeMonitor.vectorscope(px, step = 1)
        val center = vec.grid / 2
        assertEquals(100, vec.bins[center * vec.grid + center])
        assertEquals(100, vec.max)
    }

    @Test
    fun `过曝欠曝比例与抽样步长`() {
        val px = IntArray(10) { i -> if (i < 4) argb(255, 255, 255) else if (i < 6) argb(0, 0, 0) else argb(128, 128, 128) }
        val c = ScopeMonitor.clipping(px, step = 1)
        assertEquals(0.4f, c.overRatio, 1e-5f)
        assertEquals(0.2f, c.underRatio, 1e-5f)
        assertEquals(10, c.samples)
        assertEquals(0, ScopeMonitor.clipping(px, count = 0).samples)
    }

    @Test
    fun `斑马纹只标记越界格子`() {
        val w = 16; val h = 16
        val px = IntArray(w * h) { i -> if (i < w * 4) argb(255, 255, 255) else argb(128, 128, 128) }
        val z = ScopeMonitor.zebra(px, w, h, step = 1)
        val flagged = z.count { it }
        assertTrue(flagged > 0)
        assertTrue(flagged < z.size / 2)
        // 画面上部应为过曝区
        assertTrue(z[0])
        assertEquals(false, z[z.size - 1])
    }

    @Test
    fun `空输入不崩溃`() {
        val wave = ScopeMonitor.waveform(IntArray(0), 0, 0)
        assertTrue(wave.red.all { it == 0 })
        assertEquals(1, wave.max)
        assertEquals(1, ScopeMonitor.vectorscope(IntArray(0)).max)
        assertEquals(false, ScopeMonitor.zebra(IntArray(0), 0, 0).any { it })
    }
}
