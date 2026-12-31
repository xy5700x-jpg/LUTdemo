package com.example.lutdemo.core.adjust

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * 自动拉直：通过边缘方向直方图估计画面里「近乎水平的直线」的倾斜角。
 *
 * 做法：对亮度做 Sobel 梯度，取梯度方向接近竖直（|倾角| ≤ 20°）的强边缘像素，
 * 用梯度幅值加权统计「边缘本身相对水平的倾角」，取峰值即为画面的倾斜角。
 * 完全不用霍夫变换 / 模型，纯数组运算，JVM 可直接单测。
 *
 * 约定：图像坐标 y 向下，角度顺时针为正（与 [com.example.lutdemo.core.params.Geometry.straighten] 一致）。
 * 返回的是「需要施加的 straighten 值」：画面里的直线顺时针歪了 θ，就返回 -θ 把画面逆时针转回水平。
 */
object AutoStraighten {

    /** 搜索范围（度） */
    private const val MAX_ANGLE = 20f
    private const val BIN = 0.5f
    private const val BIN_COUNT = 81 // -20..20 每 0.5° 一格

    data class Result(
        /** 建议的拉直角度（-20..20，可直接写进 Geometry.straighten） */
        val straighten: Float,
        /** 置信度 0f..1f：峰值越突出越接近 1；低于 0.15 时建议不自动拉直 */
        val confidence: Float
    )

    /**
     * @param pixels ARGB 数组（width × height）
     * @param step   采样步长，统计时每隔 step 像素取一个采样点（大图更快）
     */
    fun detect(pixels: IntArray, width: Int, height: Int, step: Int = 1): Result {
        if (width < 16 || height < 16 || pixels.size < width * height) return Result(0f, 0f)
        val s = step.coerceAtLeast(1)
        val hist = FloatArray(BIN_COUNT)
        var totalWeight = 0f

        var y = s
        while (y < height - s) {
            var x = s
            while (x < width - s) {
                val tl = luma(pixels[(y - s) * width + (x - s)])
                val tc = luma(pixels[(y - s) * width + x])
                val tr = luma(pixels[(y - s) * width + (x + s)])
                val ml = luma(pixels[y * width + (x - s)])
                val mr = luma(pixels[y * width + (x + s)])
                val bl = luma(pixels[(y + s) * width + (x - s)])
                val bc = luma(pixels[(y + s) * width + x])
                val br = luma(pixels[(y + s) * width + (x + s)])
                x += s

                val gx = (tr + 2f * mr + br) - (tl + 2f * ml + bl)
                val gy = (bl + 2f * bc + br) - (tl + 2f * tc + tr)
                val mag = sqrt(gx * gx + gy * gy)
                if (mag < 60f) continue
                // 只关心接近水平的边缘：水平边缘的梯度方向接近竖直（|gx| 远小于 |gy|）
                if (abs(gx) > abs(gy) * 0.45f) continue
                // 边缘本身的倾角：水平线倾角 θ 时梯度法线为 (-sinθ, cosθ)
                val theta = Math.toDegrees(atan2((-gx).toDouble(), gy.toDouble())).toFloat()
                if (abs(theta) > MAX_ANGLE) continue
                val bin = ((theta + MAX_ANGLE) / BIN).toInt().coerceIn(0, BIN_COUNT - 1)
                hist[bin] += mag
                totalWeight += mag
            }
            y += s
        }
        if (totalWeight <= 0f) return Result(0f, 0f)

        // 峰值（3 格平滑，避免单像素噪声）
        var bestBin = -1
        var bestValue = 0f
        for (i in 0 until BIN_COUNT) {
            val v = hist[i] + (if (i > 0) hist[i - 1] * 0.5f else 0f) + (if (i < BIN_COUNT - 1) hist[i + 1] * 0.5f else 0f)
            if (v > bestValue) {
                bestValue = v
                bestBin = i
            }
        }
        if (bestBin < 0) return Result(0f, 0f)

        // 抛物线插值细化峰值位置
        var refined = bestBin.toFloat()
        if (bestBin in 1 until BIN_COUNT - 1) {
            val left = hist[bestBin - 1]
            val center = hist[bestBin]
            val right = hist[bestBin + 1]
            val denom = left - 2f * center + right
            if (abs(denom) > 1e-6f) {
                refined += ((left - right) / (2f * denom)).coerceIn(-0.5f, 0.5f)
            }
        }
        val tilt = refined * BIN - MAX_ANGLE // 画面中直线的倾斜角（顺时针为正）
        val mean = totalWeight / BIN_COUNT
        val prominence = if (mean > 0f) bestValue / mean else 0f
        val confidence = ((prominence - 1.5f) / 6f).coerceIn(0f, 1f)
        // 需要施加的拉直角度 = -倾斜角
        return Result(-tilt.coerceIn(-MAX_ANGLE, MAX_ANGLE), confidence)
    }

    private fun luma(color: Int): Float =
        0.2126f * ((color shr 16) and 0xFF) + 0.7152f * ((color shr 8) and 0xFF) + 0.0722f * (color and 0xFF)
}
