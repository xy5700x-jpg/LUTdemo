package com.example.lutdemo.core.adjust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class AutoStraightenTest {

    /**
     * 生成一幅「黑底 + 一条倾角为 deg 的抗锯齿白色粗线」的图。
     * 用像素到理想直线的有符号距离计算亮度（软过渡），避免硬台阶边缘
     * 让 Sobel 梯度全部落在 0° 的阶梯上（那不符合真实照片的连续边缘）。
     */
    private fun tiltedLine(width: Int, height: Int, deg: Float): IntArray {
        val out = IntArray(width * height)
        val rad = Math.toRadians(deg.toDouble())
        // 直线方向 (dx, dy)，法线 (nx, ny)
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val nx = -dy
        val ny = dx
        val cx = width / 2f
        val cy = height / 2f
        val halfLen = width * 0.42f
        val halfWidth = 2.2f
        for (y in 0 until height) {
            for (x in 0 until width) {
                val rx = x + 0.5f - cx
                val ry = y + 0.5f - cy
                val along = rx * dx + ry * dy
                val dist = kotlin.math.abs(rx * nx + ry * ny)
                val v = when {
                    kotlin.math.abs(along) > halfLen -> 0
                    dist >= halfWidth + 1f -> 0
                    dist <= halfWidth - 1f -> 255
                    else -> ((halfWidth + 1f - dist) / 2f * 255f).toInt()
                }
                out[y * width + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        return out
    }

    @Test
    fun detectsClockwiseTilt() {
        // 直线顺时针歪 +8°，建议角度应接近 -8°
        val pixels = tiltedLine(200, 200, 8f)
        val r = AutoStraighten.detect(pixels, 200, 200)
        assertTrue("置信度过低：${r.confidence}", r.confidence > 0.1f)
        assertEquals("建议角度应接近 -8°，实际 ${r.straighten}", -8f, r.straighten, 2.5f)
    }

    @Test
    fun detectsCounterClockwiseTilt() {
        val pixels = tiltedLine(200, 200, -12f)
        val r = AutoStraighten.detect(pixels, 200, 200)
        assertTrue("置信度过低：${r.confidence}", r.confidence > 0.1f)
        assertEquals("建议角度应接近 +12°，实际 ${r.straighten}", 12f, r.straighten, 3f)
    }

    @Test
    fun horizontalLineNeedsAlmostNoChange() {
        val pixels = tiltedLine(200, 200, 0.4f)
        val r = AutoStraighten.detect(pixels, 200, 200)
        assertTrue("近水平画面建议角应很小，实际 ${r.straighten}", kotlin.math.abs(r.straighten) < 2.5f)
    }

    @Test
    fun blankImageHasNoConfidence() {
        val pixels = IntArray(200 * 200) { (0xFF shl 24) or 0x00808080 }
        val r = AutoStraighten.detect(pixels, 200, 200)
        assertEquals(0f, r.confidence, 1e-6f)
        assertEquals(0f, r.straighten, 1e-6f)
    }
}
