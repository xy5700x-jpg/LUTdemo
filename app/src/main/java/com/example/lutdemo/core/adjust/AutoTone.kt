package com.example.lutdemo.core.adjust

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * 自动校色：只基于图像自身的统计（直方图 / 色偏），不依赖任何模型，纯 JVM 可单测。
 *
 * 输出与手动滑块同一套参数（-100..100），调用方合并进 [com.example.lutdemo.core.params.Adjustments]：
 * - 曝光：让亮度中位数趋向 0.46（sRGB 空间），限制在 ±2 EV
 * - 白色 / 黑色色阶：按 99.5% / 0.5% 分位数把白场 / 黑场拉到位
 * - 高光：高光已贴顶（≥250）时压一点保护细节；阴影：画面整体偏暗且黑位已死时提一点
 * - 对比度：按动态范围（99.5% - 0.5%）自适应，低反差加对比、高反差略收
 * - 白平衡：只统计中间调（亮度 24..232）的 R/G/B 均值，用 [WhiteBalancePicker] 同一套模型反推色温 / 色调
 */
object AutoTone {

    data class Suggestion(
        val exposure: Float = 0f,
        val contrast: Float = 0f,
        val highlights: Float = 0f,
        val shadows: Float = 0f,
        val whites: Float = 0f,
        val blacks: Float = 0f,
        val temperature: Float = 0f,
        val tint: Float = 0f
    )

    /** 中性建议（画面已经均衡时返回） */
    val NEUTRAL = Suggestion()

    /**
     * @param pixels ARGB 像素数组
     * @param step   采样步长（≥1；预览统计时用 4 左右即可）
     */
    fun analyze(pixels: IntArray, step: Int = 1): Suggestion {
        if (pixels.isEmpty()) return NEUTRAL
        val stride = step.coerceAtLeast(1)
        val hist = IntArray(256)
        var count = 0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var midCount = 0
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            i += stride
            if (((p ushr 24) and 0xFF) < 8) continue
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val y = (0.2126f * r + 0.7152f * g + 0.0722f * b).roundToInt().coerceIn(0, 255)
            hist[y]++
            count++
            if (y in 24..232) {
                sumR += r
                sumG += g
                sumB += b
                midCount++
            }
        }
        if (count < 16) return NEUTRAL

        val pLow = percentile(hist, count, 0.005f)
        val pHigh = percentile(hist, count, 0.995f)
        val median = percentile(hist, count, 0.5f)

        // 曝光：中位亮度 0.46 为目标（sRGB 感知空间）
        val target = 0.46
        val current = (median.coerceAtLeast(1)) / 255.0
        val ev = (ln(target / current) / ln(2.0)).coerceIn(-2.0, 2.0)
        val exposure = (ev / 2.0 * 100.0).coerceIn(-100.0, 100.0).toFloat()

        // 近乎纯色的画面（直方图挤在一个极窄区间）：没有影调信息可推断，
        // 只保留曝光 / 白平衡，不动对比与黑白场，避免把一张灰卡拉出莫名其妙的参数
        val degenerate = pHigh - pLow < 4

        // 白色 / 黑色色阶：把 0.5% / 99.5% 分位拉到接近端点
        val whites = if (degenerate) 0f else ((238f - pHigh) / 238f * 100f * 0.55f).coerceIn(-35f, 45f)
        val blacks = if (degenerate) 0f else ((10f - pLow) / 100f * 100f * 0.55f).coerceIn(-45f, 35f)

        // 对比度：低动态范围加对比，高动态范围略收
        val dynamicRange = (pHigh - pLow) / 255f
        val contrast = if (degenerate) 0f else ((0.70f - dynamicRange) / 0.70f * 65f).coerceIn(-12f, 38f)

        // 高光保护 / 阴影提亮
        val highlights = if (pHigh >= 250) -((pHigh - 244f) / 11f * 30f).coerceIn(0f, 35f) else 0f
        val shadows = if (pLow <= 5 && median < 90) 18f else 0f

        // 白平衡：中间调均值（画面已经灰平就不动）
        var temperature = 0f
        var tint = 0f
        if (midCount > count / 10) {
            val meanR = (sumR / midCount).toFloat()
            val meanG = (sumG / midCount).toFloat()
            val meanB = (sumB / midCount).toFloat()
            val suggestion = WhiteBalancePicker.suggest(meanR, meanG, meanB)
            temperature = (suggestion.temperature * 0.85f).coerceIn(-70f, 70f)
            tint = (suggestion.tint * 0.85f).coerceIn(-70f, 70f)
        }

        return Suggestion(
            exposure = exposure,
            contrast = contrast,
            highlights = highlights,
            shadows = shadows,
            whites = whites,
            blacks = blacks,
            temperature = temperature,
            tint = tint
        )
    }

    /** 直方图上的分位数（0..1），返回 0..255 */
    private fun percentile(hist: IntArray, total: Int, fraction: Float): Int {
        val target = (total * fraction).roundToInt().coerceIn(1, total)
        var acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= target) return v
        }
        return 255
    }

    /** 建议是否基本中性（变化很小，调用方可以提示「画面已经很均衡」） */
    fun isSmall(s: Suggestion): Boolean =
        abs(s.exposure) < 4f && abs(s.contrast) < 4f && abs(s.whites) < 4f &&
            abs(s.blacks) < 4f && abs(s.temperature) < 3f && abs(s.tint) < 3f
}
