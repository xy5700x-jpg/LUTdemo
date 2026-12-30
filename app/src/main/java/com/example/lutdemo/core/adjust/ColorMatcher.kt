package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * 参考图追色：统计参考图与当前图的色彩分布（均值 / 对比度 / 饱和度），
 * 反推出曝光、色温、色调、对比度、饱和度五组参数，直接套用到当前图。
 *
 * 纯数学、无依赖、不保存网络请求，且完全可单元测试。
 */
object ColorMatcher {

    /** 一张图的统计量（0..255 空间，饱和度 0..1） */
    data class ImageStats(
        val meanR: Float,
        val meanG: Float,
        val meanB: Float,
        val lumaMean: Float,
        val lumaStd: Float,
        val saturation: Float
    )

    /** 从像素数组统计（自动跳过透明像素）；没有有效像素返回 null */
    fun stats(pixels: IntArray, count: Int = pixels.size, step: Int = 1): ImageStats? {
        val stride = step.coerceAtLeast(1)
        var n = 0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumL = 0.0
        var sumL2 = 0.0
        var sumSat = 0.0
        val end = count.coerceAtMost(pixels.size)
        var i = 0
        while (i < end) {
            val p = pixels[i]
            if (((p ushr 24) and 0xFF) >= 8) {
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val l = 0.2126 * r + 0.7152 * g + 0.0722 * b
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                sumR += r
                sumG += g
                sumB += b
                sumL += l
                sumL2 += l * l
                sumSat += if (maxC <= 0) 0.0 else (maxC - minC).toDouble() / maxC
                n++
            }
            i += stride
        }
        if (n == 0) return null
        val meanL = sumL / n
        val variance = (sumL2 / n - meanL * meanL).coerceAtLeast(0.0)
        return ImageStats(
            meanR = (sumR / n).toFloat(),
            meanG = (sumG / n).toFloat(),
            meanB = (sumB / n).toFloat(),
            lumaMean = meanL.toFloat(),
            lumaStd = sqrt(variance).toFloat(),
            saturation = (sumSat / n).toFloat()
        )
    }

    /**
     * 根据「当前图 → 参考图」的差异推算全局光效参数。
     * 结果始终落在合法范围（-100..100），不会因为极端数据溢出。
     */
    fun suggest(source: ImageStats, reference: ImageStats): Adjustments {
        // 曝光：平均亮度比 → EV，再映射到 -100..100（±2 EV 对应 ±100）
        val ratio = (reference.lumaMean + 1f) / (source.lumaMean + 1f)
        val ev = ln(ratio.toDouble()) / ln(2.0)
        val exposure = (ev / 2.0 * 100.0).coerceIn(-100.0, 100.0).toFloat()

        // 色温：R-B 通道平衡差
        val srcWarm = source.meanR - source.meanB
        val refWarm = reference.meanR - reference.meanB
        val temperature = ((refWarm - srcWarm) / 64f * 100f).coerceIn(-100f, 100f)

        // 色调：G 相对 (R+B)/2 的偏移差，正值偏品红
        val srcTint = ((source.meanR + source.meanB) / 2f - source.meanG)
        val refTint = ((reference.meanR + reference.meanB) / 2f - reference.meanG)
        val tint = ((refTint - srcTint) / 32f * 100f).coerceIn(-100f, 100f)

        // 对比度：亮度标准差之比
        val stdRatio = (reference.lumaStd + 4f) / (source.lumaStd + 4f)
        val contrast = ((stdRatio - 1f) * 120f).coerceIn(-100f, 100f)

        // 饱和度：平均饱和度之比
        val satRatio = (reference.saturation + 0.02f) / (source.saturation + 0.02f)
        val saturation = ((satRatio - 1f) * 90f).coerceIn(-100f, 100f)

        return Adjustments(
            exposure = exposure,
            temperature = temperature,
            tint = tint,
            contrast = contrast,
            saturation = saturation
        )
    }

    /** 判断两张图是否已经很接近（用于提示），阈值宽松 */
    fun isClose(source: ImageStats, reference: ImageStats): Boolean =
        abs(source.lumaMean - reference.lumaMean) < 6f &&
            abs(source.saturation - reference.saturation) < 0.05f &&
            abs((source.meanR - source.meanB) - (reference.meanR - reference.meanB)) < 6f
}
