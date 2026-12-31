package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.SplitTone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 一张图的轻量色彩统计（纯 Kotlin，JVM 单测可直接构造） */
data class AiImageStats(
    val meanLuma: Float = 0.5f,
    val p05: Float = 0f,
    val p95: Float = 1f,
    val stdLuma: Float = 0.2f,
    val meanSaturation: Float = 0.3f,
    /** 暖度 -1..1（R 均值 - B 均值） */
    val warmth: Float = 0f,
    val darkRatio: Float = 0f,
    val brightRatio: Float = 0f,
    val blueRatio: Float = 0f,
    val greenRatio: Float = 0f,
    val skinRatio: Float = 0f,
    val samples: Int = 0
) {
    val dynamicRange: Float get() = p95 - p05

    /**
     * 给纯文本模型（不支持图片输入）的可读摘要：
     * 不传图时把这段写进提示词，让模型凭客观统计推断影调 / 色调，参数保守。
     */
    fun summary(): String = buildString {
        append("平均亮度 ").append(pct(meanLuma))
        append("，动态范围(P95-P05) ").append(pct(dynamicRange))
        append("，对比度(亮度标准差) ").append(pct(stdLuma))
        append("，平均饱和度 ").append(pct(meanSaturation))
        append("，冷暖 ").append(if (warmth >= 0f) "偏暖+" else "偏冷-").append(pct(abs(warmth)))
        append("，暗部像素占比 ").append(pct(darkRatio))
        append("，高光像素占比 ").append(pct(brightRatio))
        append("，蓝色调占比 ").append(pct(blueRatio))
        append("，绿色调占比 ").append(pct(greenRatio))
        append("，肤色占比 ").append(pct(skinRatio))
    }

    private fun pct(v: Float): String = "${(v.coerceIn(0f, 1f) * 100f).roundToInt()}%"
}

/**
 * 离线「本地智能」顾问：无 Key / 无网络 / 云端失败时的兜底。
 *
 * 不是深度学习模型，而是把直方图分位、色彩分布、冷暖、肤色 / 天空 / 植被占比
 * 映射成一套保守的修图参数（与 AutoTone 互补：AutoTone 校色，这里额外给场景与风格建议）。
 * 优点：完全离线、零延迟、不上传任何图片、结果稳定可复现，且能被 JVM 单测覆盖。
 */
object LocalSceneAdvisor {

    /** 从 ARGB 整数数组统计（0xAARRGGBB；步长抽样，避免全图遍历） */
    fun stats(pixels: IntArray, width: Int, height: Int, step: Int = 4): AiImageStats {
        if (pixels.isEmpty() || width <= 0 || height <= 0) return AiImageStats()
        val bins = IntArray(64)
        var count = 0
        var sumLuma = 0f
        var sumLuma2 = 0f
        var sumSat = 0f
        var sumWarm = 0f
        var dark = 0
        var bright = 0
        var blue = 0
        var green = 0
        var skin = 0
        val s = step.coerceAtLeast(1)
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val c = pixels[y * width + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val rf = r / 255f
                val gf = g / 255f
                val bf = b / 255f
                val luma = (0.2126f * rf + 0.7152f * gf + 0.0722f * bf).coerceIn(0f, 1f)
                val mx = max(rf, max(gf, bf))
                val mn = min(rf, min(gf, bf))
                val sat = if (mx <= 1e-6f) 0f else (mx - mn) / mx
                bins[(luma * 63f).toInt().coerceIn(0, 63)]++
                count++
                sumLuma += luma
                sumLuma2 += luma * luma
                sumSat += sat
                sumWarm += rf - bf
                if (luma < 0.18f) dark++
                if (luma > 0.85f) bright++
                if (bf > rf * 1.12f && bf > gf * 1.02f && luma > 0.25f) blue++
                if (gf > rf * 1.08f && gf > bf * 1.08f && sat > 0.15f) green++
                // 粗略肤色：暖色、低饱和偏红、中等亮度
                if (rf > gf && gf > bf && rf - bf < 0.45f && sat in 0.12f..0.6f && luma in 0.25f..0.85f) skin++
                x += s
            }
            y += s
        }
        if (count == 0) return AiImageStats()
        val n = count.toFloat()
        fun percentile(p: Float): Float {
            val target = (p * count).toInt().coerceIn(0, count - 1)
            var acc = 0
            for (i in bins.indices) {
                acc += bins[i]
                if (acc > target) return i / 63f
            }
            return 1f
        }
        val mean = sumLuma / n
        return AiImageStats(
            meanLuma = mean,
            p05 = percentile(0.05f),
            p95 = percentile(0.95f),
            stdLuma = kotlin.math.sqrt(max(0f, sumLuma2 / n - mean * mean)),
            meanSaturation = sumSat / n,
            warmth = (sumWarm / n).coerceIn(-1f, 1f),
            darkRatio = dark / n,
            brightRatio = bright / n,
            blueRatio = blue / n,
            greenRatio = green / n,
            skinRatio = skin / n,
            samples = count
        )
    }

    /** 场景标签 -> 推荐 LUT id 与一句话思路 */
    private data class Scene(
        val label: String,
        val lut: String?,
        val summary: String
    )

    private fun classify(s: AiImageStats): Scene = when {
        s.skinRatio > 0.16f && s.meanLuma in 0.25f..0.8f ->
            Scene("暖光人像", "portra_warm", "保护肤色，轻提暗部并加一点暖意")
        s.meanLuma < 0.3f && s.darkRatio > 0.45f ->
            Scene("夜景暗光", "cinestill_800t", "提亮暗部、压高光，保留夜色氛围")
        s.blueRatio > 0.22f && s.meanLuma > 0.2f ->
            Scene("蓝天海边", "seaside_blue", "提通透度，轻推蓝青与高光")
        s.greenRatio > 0.24f ->
            Scene("绿植风景", "forest_green", "稳住绿色不过饱和，拉开中频层次")
        s.meanLuma > 0.7f && s.darkRatio < 0.08f ->
            Scene("高调雪景", "bright_airy", "保住高光细节，轻微补对比")
        s.warmth > 0.06f && s.meanSaturation > 0.42f ->
            Scene("暖调美食", "kodak_gold", "暖度与饱和小幅加强，避免溢出")
        s.dynamicRange < 0.55f ->
            Scene("灰雾逆光", "fuji_classic", "拉开黑白场、去雾并补一点对比")
        else -> Scene("通用场景", "fuji_400h", "自然还原为主，轻度风格化")
    }

    /** 生成一套离线建议（可直接走 [AiApply.build]） */
    fun suggest(s: AiImageStats): AiResult {
        val scene = classify(s)
        val range = s.dynamicRange.coerceIn(0f, 1f)
        // 与 AutoTone 同思路：低动态范围补对比、暗部多则提阴影、高光多则压高光
        val contrast = ((0.62f - range) * 45f).coerceIn(0f, 22f)
        val exposure = ((0.46f - s.meanLuma) * 28f).coerceIn(-18f, 18f)
        val shadows = ((s.darkRatio - 0.2f) * 40f).coerceIn(0f, 20f)
        val highlights = -((s.brightRatio - 0.08f) * 55f).coerceIn(0f, 22f)
        val vibrance = ((0.32f - s.meanSaturation) * 35f).coerceIn(-8f, 16f)
        val temperature = (-s.warmth * 16f).coerceIn(-12f, 12f)
        val dehaze = if (range < 0.55f) ((0.55f - range) * 30f).coerceIn(0f, 12f) else 0f
        val variant = AiVariant(
            name = "本地智能",
            scene = scene.label,
            summary = scene.summary,
            lutId = scene.lut,
            lutStrength = 0.55f,
            adjustments = Adjustments(
                exposure = exposure,
                contrast = contrast,
                shadows = shadows,
                highlights = highlights,
                vibrance = vibrance,
                temperature = temperature,
                grain = if (s.meanLuma < 0.4f) 6f else 0f
            ),
            hsl = if (s.blueRatio > 0.2f) {
                HslAdjustments().copy(blue = HslBand(saturation = 12f, luminance = -5f))
            } else HslAdjustments(),
            colorGrading = if (s.meanLuma < 0.35f) {
                ColorGrading(shadows = SplitTone(hue = 220f, saturation = 8f))
            } else ColorGrading(),
            detail = DetailAdjustments(dehaze = dehaze, clarity = contrast * 0.4f),
            confidence = 0.55f
        )
        return AiResult(
            task = AiTask.AUTO,
            variants = listOf(variant),
            critique = "离线顾问依据画面统计给出保守建议；配置云端 Key 可获得语义级分析与指令修图。",
            model = "local",
            offline = true
        )
    }

    /** 便捷入口：直接给像素数组 */
    fun analyze(pixels: IntArray, width: Int, height: Int, step: Int = 4): AiResult =
        suggest(stats(pixels, width, height, step))
}
