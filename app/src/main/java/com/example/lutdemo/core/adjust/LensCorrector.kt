package com.example.lutdemo.core.adjust

import android.graphics.Bitmap
import com.example.lutdemo.core.params.LensCorrection
import kotlin.math.sqrt

/**
 * 镜头校正：畸变（桶形 / 枕形）、暗角补偿、横向色散（红蓝色边）。
 *
 * 纯径向模型，双线性重采样：
 * - 归一化坐标按短半轴统一（nx, ny，角点 r² = 1），保证不同宽高比观感一致
 * - 畸变：输出像素在半径 r 处采样源半径 `r * (1 + k·r²) / (1 + k)`。
 *   k > 0（正值）时画面四角向内收，等效于校正桶形畸变（同时自动缩放避免露出黑角）
 * - 暗角补偿：按 `1 + v·r²` 提亮 / 压暗（v 由滑块 -100..100 映射到 ±0.8）
 * - 色散：红 / 蓝通道的采样半径分别乘 `1 ± c·r²`（c 由滑块映射到 ±0.02），绿色不变
 *
 * 纯 Kotlin 数组实现，输入输出都是 ARGB IntArray，便于单元测试。
 */
object LensCorrector {

    /** 是否有任何一项非中性 */
    fun isActive(lens: LensCorrection): Boolean =
        lens.distortion != 0f || lens.vignette != 0f || lens.chromatic != 0f

    /** 就地处理位图（需要 ARGB_8888） */
    fun apply(bitmap: Bitmap, lens: LensCorrection) {
        if (!isActive(lens)) return
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return
        val src = IntArray(width * height)
        bitmap.getPixels(src, 0, width, 0, 0, width, height)
        val out = processArray(src, width, height, lens)
        bitmap.setPixels(out, 0, width, 0, 0, width, height)
    }

    /** 返回校正后的新数组（不修改入参） */
    fun processArray(pixels: IntArray, width: Int, height: Int, lens: LensCorrection): IntArray {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return pixels.copyOf()
        if (!isActive(lens)) return pixels.copyOf()

        val k = (lens.distortion.coerceIn(-100f, 100f) / 100f) * 0.35f
        val v = (lens.vignette.coerceIn(-100f, 100f) / 100f) * 0.8f
        val c = (lens.chromatic.coerceIn(-100f, 100f) / 100f) * 0.02f
        val hasDistortion = k != 0f
        val hasVignette = v != 0f
        val hasChroma = c != 0f

        val cx = (width - 1) / 2f
        val cy = (height - 1) / 2f
        // 短半轴作为归一化基准；角点处 r² ≈ 1（正方形时正好 1，长方形略大于 1）
        val halfW = cx.coerceAtLeast(1f)
        val halfH = cy.coerceAtLeast(1f)
        val norm = if (width >= height) halfH else halfW
        val out = IntArray(width * height)
        val distortScale = if (hasDistortion) 1f / (1f + k) else 1f

        for (y in 0 until height) {
            val ny = (y - cy) / norm
            for (x in 0 until width) {
                val nx = (x - cx) / norm
                val r2 = nx * nx + ny * ny
                val dScale = if (hasDistortion) (1f + k * r2) * distortScale else 1f
                val baseX = cx + nx * dScale * norm
                val baseY = cy + ny * dScale * norm

                val r: Int
                val g: Int
                val b: Int
                if (hasChroma) {
                    val rScale = (1f + c * r2) / (if (c > 0f) 1f + c else 1f)
                    val bScale = (1f - c * r2) / (if (c < 0f) 1f - c else 1f)
                    r = sampleChannel(pixels, width, height, cx + (baseX - cx) * rScale, cy + (baseY - cy) * rScale, SAMPLE_R)
                    g = sampleChannel(pixels, width, height, baseX, baseY, SAMPLE_G)
                    b = sampleChannel(pixels, width, height, cx + (baseX - cx) * bScale, cy + (baseY - cy) * bScale, SAMPLE_B)
                } else {
                    r = sampleChannel(pixels, width, height, baseX, baseY, SAMPLE_R)
                    g = sampleChannel(pixels, width, height, baseX, baseY, SAMPLE_G)
                    b = sampleChannel(pixels, width, height, baseX, baseY, SAMPLE_B)
                }

                var or = r
                var og = g
                var ob = b
                if (hasVignette) {
                    val gain = (1f + v * r2).coerceIn(0.2f, 2.2f)
                    or = (or * gain + 0.5f).toInt().coerceIn(0, 255)
                    og = (og * gain + 0.5f).toInt().coerceIn(0, 255)
                    ob = (ob * gain + 0.5f).toInt().coerceIn(0, 255)
                }
                val alpha = pixels[y * width + x] and 0xFF000000.toInt()
                out[y * width + x] = alpha or (or shl 16) or (og shl 8) or ob
            }
        }
        return out
    }

    private const val SAMPLE_R = 0
    private const val SAMPLE_G = 1
    private const val SAMPLE_B = 2

    /** 双线性采样单个通道（边界 clamp） */
    private fun sampleChannel(pixels: IntArray, width: Int, height: Int, fx: Float, fy: Float, channel: Int): Int {
        val x = fx.coerceIn(0f, (width - 1).toFloat())
        val y = fy.coerceIn(0f, (height - 1).toFloat())
        val x0 = x.toInt().coerceAtMost(width - 1)
        val y0 = y.toInt().coerceAtMost(height - 1)
        val x1 = (x0 + 1).coerceAtMost(width - 1)
        val y1 = (y0 + 1).coerceAtMost(height - 1)
        val tx = x - x0
        val ty = y - y0
        val c00 = channelOf(pixels[y0 * width + x0], channel)
        val c10 = channelOf(pixels[y0 * width + x1], channel)
        val c01 = channelOf(pixels[y1 * width + x0], channel)
        val c11 = channelOf(pixels[y1 * width + x1], channel)
        val top = c00 + (c10 - c00) * tx
        val bottom = c01 + (c11 - c01) * tx
        return (top + (bottom - top) * ty + 0.5f).toInt().coerceIn(0, 255)
    }

    private fun channelOf(color: Int, channel: Int): Float = when (channel) {
        SAMPLE_R -> ((color shr 16) and 0xFF).toFloat()
        SAMPLE_G -> ((color shr 8) and 0xFF).toFloat()
        else -> (color and 0xFF).toFloat()
    }

    /** 任意两点径向距离（测试辅助） */
    @Suppress("unused")
    private fun radius(nx: Float, ny: Float): Float = sqrt(nx * nx + ny * ny)
}
