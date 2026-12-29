package com.example.lutdemo.core.analyze

import android.graphics.Bitmap
import com.example.lutdemo.core.params.Adjustments
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 照片体检评分（各项 0..100，越高越好）。
 *
 * @param exposure    曝光：亮度均值是否落在中性区间
 * @param contrast    对比度：亮度分布是否拉开（标准差）
 * @param whiteBalance 白平衡：R/G/B 通道是否偏色
 * @param clarity     清晰度：相邻像素差分是否足够（代理拉普拉斯方差）
 * @param overall     四项平均
 * @param weakPoints  低于阈值的弱项文案列表
 */
data class PhotoScore(
    val exposure: Int,
    val contrast: Int,
    val whiteBalance: Int,
    val clarity: Int,
    val overall: Int,
    val weakPoints: List<String>
)

/**
 * 纯传统统计的照片分析器：不调用任何 AI 模型，只基于直方图 / 通道均值 / 相邻差分
 * 给出体检评分和一套保守的自动调色建议。
 *
 * 所有计算在后台线程完成；输入应为未套 LUT 的原片，避免已有调色污染判断。
 */
object PhotoAnalyzer {

    /** 分析结果：评分 + 一套可直接套用的保守参数建议 */
    data class Result(val score: PhotoScore, val suggested: Adjustments)

    private const val WEAK_THRESHOLD = 60

    fun analyze(bitmap: Bitmap): Result {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) {
            val neutral = PhotoScore(100, 100, 100, 100, 100, emptyList())
            return Result(neutral, Adjustments())
        }

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // 步长抽样：大图只取约五万个样本，统计足够且不卡线程
        val total = w * h
        val stride = sqrt(total / 50_000.0).toInt().coerceAtLeast(1)

        var n = 0
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var lSum = 0.0
        var lSqSum = 0.0
        var diffSum = 0.0
        var diffCount = 0

        fun lum(r: Int, g: Int, b: Int) = 0.2126 * r + 0.7152 * g + 0.0722 * b

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val color = pixels[y * w + x]
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                val l = lum(r, g, b)
                rSum += r; gSum += g; bSum += b
                lSum += l; lSqSum += l * l
                n++

                // 清晰度：与右邻、下邻的亮度差分均值（边界处跳过）
                if (x + 1 < w) {
                    val rc = pixels[y * w + x + 1]
                    diffSum += abs(l - lum(rc shr 16 and 0xFF, rc shr 8 and 0xFF, rc and 0xFF))
                    diffCount++
                }
                if (y + 1 < h) {
                    val bc = pixels[(y + 1) * w + x]
                    diffSum += abs(l - lum(bc shr 16 and 0xFF, bc shr 8 and 0xFF, bc and 0xFF))
                    diffCount++
                }
                x += stride
            }
            y += stride
        }

        val meanR = rSum / n
        val meanG = gSum / n
        val meanB = bSum / n
        val meanL = lSum / n
        val varL = (lSqSum / n) - meanL * meanL
        val stdL = sqrt(varL.coerceAtLeast(0.0))
        val clarityDiff = if (diffCount > 0) diffSum / diffCount else 0.0

        // —— 各项评分 ——
        val exposure = scoreExposure(meanL)
        val contrast = scoreContrast(stdL)
        val whiteBalance = scoreWhiteBalance(meanR, meanG, meanB)
        val clarity = scoreClarity(clarityDiff)
        val overall = ((exposure + contrast + whiteBalance + clarity) / 4f).toInt()

        val weakPoints = buildList {
            if (exposure < WEAK_THRESHOLD) add(if (meanL < 128) "画面偏暗" else "画面偏亮")
            if (contrast < WEAK_THRESHOLD) add("对比度不足，画面发灰")
            if (whiteBalance < WEAK_THRESHOLD) add(if (meanR - meanB > 0) "偏暖偏黄" else "偏冷偏蓝")
            if (clarity < WEAK_THRESHOLD) add("清晰度偏低，略发软")
        }

        val suggested = suggestAdjustments(meanL, stdL, meanR, meanG, meanB)
        return Result(PhotoScore(exposure, contrast, whiteBalance, clarity, overall, weakPoints), suggested)
    }

    /** 亮度均值越接近 128 越好 */
    private fun scoreExposure(meanL: Double): Int {
        val dist = abs(meanL - 128.0) / 128.0
        return (100 - dist * 100).coerceIn(0.0, 100.0).toInt()
    }

    /** 亮度标准差 15 以下发灰，60 以上对比充足 */
    private fun scoreContrast(stdL: Double): Int {
        val t = (stdL - 15.0) / (60.0 - 15.0)
        return (t.coerceIn(0.0, 1.0) * 100).toInt()
    }

    /** 通道间差距越小越中性 */
    private fun scoreWhiteBalance(r: Double, g: Double, b: Double): Int {
        val spread = maxOf(r, g, b) - minOf(r, g, b)
        return (100 - spread / 60.0 * 100).coerceIn(0.0, 100.0).toInt()
    }

    /** 相邻差分 8 以下偏糊，30 以上清晰 */
    private fun scoreClarity(diff: Double): Int {
        val t = (diff - 8.0) / (30.0 - 8.0)
        return (t.coerceIn(0.0, 1.0) * 100).toInt()
    }

    /**
     * 生成保守的自动调色建议。
     * 幅度压在 ±30 以内，避免一步调过头，留出手动微调空间。
     */
    private fun suggestAdjustments(
        meanL: Double,
        stdL: Double,
        meanR: Double,
        meanG: Double,
        meanB: Double
    ): Adjustments {
        // 亮度：偏暗抬一点，偏亮压一点
        val brightness = ((128 - meanL) / 128.0 * 100).coerceIn(-30.0, 30.0).toFloat()

        // 对比度：发灰才补，对比已足就不动
        val contrast = when {
            stdL < 35.0 -> ((35.0 - stdL) / 35.0 * 25).coerceIn(0.0, 25.0).toFloat()
            stdL > 65.0 -> -15f
            else -> 0f
        }

        // 色温：偏暖（R 明显高于 B）往冷收，偏冷往暖收
        val rb = meanR - meanB
        val temperature = when {
            rb > 8.0 -> -(rb / 60.0 * 20).coerceIn(-20.0, 0.0).toFloat()
            rb < -8.0 -> (-rb / 60.0 * 20).coerceIn(0.0, 20.0).toFloat()
            else -> 0f
        }

        // 饱和度：通道整体接近灰度才轻微加一点
        val colorSpread = maxOf(meanR, meanG, meanB) - minOf(meanR, meanG, meanB)
        val saturation = if (colorSpread < 12.0) 10f else 0f

        return Adjustments(
            brightness = brightness,
            contrast = contrast,
            saturation = saturation,
            temperature = temperature,
            tint = 0f,
            vignette = 0f
        )
    }
}
