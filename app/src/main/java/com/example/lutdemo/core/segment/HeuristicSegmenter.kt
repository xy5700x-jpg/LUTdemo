package com.example.lutdemo.core.segment

import com.example.lutdemo.core.params.SegmentClass
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * 端侧启发式分割（纯 Kotlin，可 JVM 单测，零模型依赖）。
 *
 * 用途：TFLite 人物模型只覆盖 PERSON，天空 / 主体 / 背景由这里给出；
 * 低内存设备或模型加载失败时，它也作为完整的降级路径。
 * 思路是「颜色 + 位置 + 连通上缘」的轻量打分再做盒式平滑，不做深度学习推理。
 */
object HeuristicSegmenter {

    data class Result(
        val width: Int,
        val height: Int,
        val weights: FloatArray,
        val confidence: Float,
        val method: String = "heuristic"
    )

    fun segment(pixels: IntArray, width: Int, height: Int, target: SegmentClass): Result {
        if (width <= 0 || height <= 0 || pixels.isEmpty()) {
            return Result(1, 1, FloatArray(1), 0f)
        }
        val n = width * height
        val score = FloatArray(n)
        var sum = 0f
        for (y in 0 until height) {
            val v = y / height.toFloat()
            for (x in 0 until width) {
                val i = y * width + x
                val c = pixels.getOrElse(i) { 0 }
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val s = when (target) {
                    SegmentClass.SKY -> skyScore(r, g, b, lum, v)
                    SegmentClass.PERSON -> skinScore(r, g, b) * centerBias(x, y, width, height)
                    SegmentClass.FOREGROUND -> saliency(pixels, width, height, x, y, r, g, b)
                    SegmentClass.BACKGROUND -> 1f - saliency(pixels, width, height, x, y, r, g, b)
                }
                score[i] = s.coerceIn(0f, 1f)
                sum += score[i]
            }
        }
        val smoothed = boxBlur(boxBlur(score, width, height, 2), width, height, 2)
        if (target == SegmentClass.SKY) keepTopConnected(smoothed, width, height, 0.35f)
        var sum2 = 0f
        for (i in 0 until n) sum2 += smoothed[i]
        val confidence = (sum2 / n).coerceIn(0f, 1f)
        return Result(width, height, smoothed, confidence)
    }

    /** 天空：偏蓝 / 明亮低饱和 / 位于画面上部 */
    private fun skyScore(r: Float, g: Float, b: Float, lum: Float, v: Float): Float {
        val blue = (b - (r + g) * 0.5f).coerceAtLeast(0f) * 3f
        val bright = (lum - 0.35f).coerceAtLeast(0f) * 1.6f
        val neutral = 1f - min(1f, abs(r - g) + abs(g - b) + abs(r - b))
        val top = (1f - v * 1.35f).coerceAtLeast(0f)
        return (blue * 0.55f + bright * 0.35f + neutral * 0.2f) * (0.35f + top * 0.9f)
    }

    /** 肤色：Cr/Cb 经验范围 + 中心偏置 */
    private fun skinScore(r: Float, g: Float, b: Float): Float {
        val rr = r * 255f
        val gg = g * 255f
        val bb = b * 255f
        val ok = rr > 95f && gg > 40f && bb > 20f &&
            rr > gg && rr > bb && (rr - min(gg, bb)) > 15f && abs(rr - gg) > 15f
        return if (ok) 0.85f else 0f
    }

    private fun centerBias(x: Int, y: Int, width: Int, height: Int): Float {
        val dx = (x - width / 2f) / (width / 2f)
        val dy = (y - height / 2f) / (height / 2f)
        return exp(-(dx * dx + dy * dy) * 0.8f)
    }

    /** 中心显著性：与四角平均色的差异 + 中心距离 */
    private fun saliency(
        pixels: IntArray, width: Int, height: Int,
        x: Int, y: Int, r: Float, g: Float, b: Float
    ): Float {
        var br = 0f; var bg = 0f; var bb = 0f; var count = 0
        val corners = listOf(0 to 0, width - 1 to 0, 0 to height - 1, width - 1 to height - 1)
        for ((cx, cy) in corners) {
            val c = pixels.getOrElse(cy * width + cx) { 0 }
            br += ((c shr 16) and 0xFF) / 255f
            bg += ((c shr 8) and 0xFF) / 255f
            bb += (c and 0xFF) / 255f
            count++
        }
        br /= count; bg /= count; bb /= count
        val diff = (abs(r - br) + abs(g - bg) + abs(b - bb)) / 3f
        return (diff * 3.5f).coerceIn(0f, 1f) * (0.45f + centerBias(x, y, width, height) * 0.55f)
    }

    /** 只保留从画面上缘连通下来的区域（天空去噪，避免地面亮斑被误判） */
    private fun keepTopConnected(weights: FloatArray, width: Int, height: Int, threshold: Float) {
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                if (weights[i] < threshold) { weights[i] = 0f; continue }
                if (y > 0 && weights[(y - 1) * width + x] <= 0f) weights[i] = 0f
            }
        }
    }

    fun boxBlur(src: FloatArray, width: Int, height: Int, radius: Int): FloatArray {
        val out = FloatArray(src.size)
        val r = radius.coerceAtLeast(0)
        for (y in 0 until height) {
            for (x in 0 until width) {
                var sum = 0f
                var count = 0
                for (dy in -r..r) {
                    val yy = (y + dy).coerceIn(0, height - 1)
                    for (dx in -r..r) {
                        val xx = (x + dx).coerceIn(0, width - 1)
                        sum += src[yy * width + xx]
                        count++
                    }
                }
                out[y * width + x] = sum / max(1, count)
            }
        }
        return out
    }
}
