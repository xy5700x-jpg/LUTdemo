package com.example.lutdemo.core.params

import kotlin.math.roundToInt

/**
 * Lightroom / Camera Raw 的 XMP 预设解析器（纯 Kotlin，无 XML 依赖）。
 *
 * 支持最常见的 `.xmp` 预设结构：`crs:Exposure2012="+0.30"` 这类属性，
 * 以及 `<crs:Exposure2012>0.3</crs:Exposure2012>` 子元素；`crs:ToneCurvePV2012`
 * 结构用 `<rdf:li>0, 0</rdf:li>` 控制点列表。
 *
 * 映射到本应用的参数体系后：曝光（EV → ±2EV 标度）、对比、高光、阴影、白/黑色阶、
 * 自然饱和度、饱和度、增量色温/色调、清晰度、纹理、去雾、锐化、降噪、颗粒、
 * 暗角、色彩分级（阴影 / 高光 / 平衡）、RGB 与分通道曲线、八色系 HSL。
 *
 * 无法表示的项（RGB 曲线以外的局部调整、镜头校正、HDR 等）忽略。
 */
object XmpPreset {

    /** 解析失败或不是相机预设时返回 null */
    fun parse(text: String): EditParams? {
        if (text.isBlank() || !text.contains("crs:")) return null
        val attrs = HashMap<String, String>()
        ATTR_REGEX.findAll(text).forEach { m ->
            attrs[m.groupValues[1]] = m.groupValues[2].trim()
        }
        ELEMENT_REGEX.findAll(text).forEach { m ->
            val name = m.groupValues[1]
            val value = m.groupValues[2].trim()
            if (value.isNotEmpty() && name != "ToneCurvePV2012") attrs[name] = value
        }
        if (attrs.isEmpty()) return null

        fun num(key: String): Float? = attrs[key]?.let { raw ->
            raw.trim().removePrefix("+").trimEnd(',').toFloatOrNull()
        }

        val adjustments = Adjustments(
            // Lightroom 的 Exposure2012 单位是 EV（-5..+5），本应用 ±2EV 对应 ±100
            exposure = num("Exposure2012")?.let { (it * 50f).coerceIn(-100f, 100f) } ?: 0f,
            contrast = num("Contrast2012")?.coerceIn(-100f, 100f) ?: 0f,
            highlights = num("Highlights2012")?.coerceIn(-100f, 100f) ?: 0f,
            shadows = num("Shadows2012")?.coerceIn(-100f, 100f) ?: 0f,
            whites = num("Whites2012")?.coerceIn(-100f, 100f) ?: 0f,
            blacks = num("Blacks2012")?.coerceIn(-100f, 100f) ?: 0f,
            temperature = (num("IncrementalTemperature") ?: num("Temperature"))?.let {
                // 绝对色温（5500 这类）无法直接映射到相对滑块，只在 |值| <= 100 时当作增量
                if (kotlin.math.abs(it) <= 100f) it.coerceIn(-100f, 100f) else 0f
            } ?: 0f,
            tint = (num("IncrementalTint") ?: num("Tint"))?.let {
                if (kotlin.math.abs(it) <= 100f) it.coerceIn(-100f, 100f) else 0f
            } ?: 0f,
            vibrance = num("Vibrance")?.coerceIn(-100f, 100f) ?: 0f,
            saturation = num("Saturation")?.coerceIn(-100f, 100f) ?: 0f,
            // Lightroom 的晕影 Amount 负值才是「加暗角」，本应用 vignette 0..100 表示变暗强度
            vignette = num("PostCropVignetteAmount")?.let { (-it).coerceIn(0f, 100f) } ?: 0f,
            grain = num("GrainAmount")?.coerceIn(0f, 100f) ?: 0f,
            grainSize = num("GrainSize")?.coerceIn(0f, 100f) ?: 35f
        )

        val detail = DetailAdjustments(
            sharpen = num("Sharpness")?.let { (it / 1.5f).coerceIn(0f, 100f) } ?: 0f,
            clarity = num("Clarity2012")?.coerceIn(-100f, 100f) ?: 0f,
            dehaze = num("Dehaze")?.coerceIn(-100f, 100f) ?: 0f,
            denoise = num("LuminanceSmoothing")?.coerceIn(0f, 100f) ?: 0f,
            texture = num("Texture")?.coerceIn(-100f, 100f) ?: 0f
        )

        val grading = ColorGrading(
            shadows = SplitTone(
                hue = num("SplitToningShadowHue")?.coerceIn(0f, 360f) ?: 0f,
                saturation = num("SplitToningShadowSaturation")?.coerceIn(0f, 100f) ?: 0f
            ),
            midtones = SplitTone(
                hue = num("ColorGradeMidtoneHue")?.coerceIn(0f, 360f) ?: 0f,
                saturation = num("ColorGradeMidtoneSat")?.coerceIn(0f, 100f) ?: 0f
            ),
            highlights = SplitTone(
                hue = num("SplitToningHighlightHue")?.coerceIn(0f, 360f) ?: 0f,
                saturation = num("SplitToningHighlightSaturation")?.coerceIn(0f, 100f) ?: 0f
            ),
            balance = num("SplitToningBalance")?.coerceIn(-100f, 100f) ?: 0f
        )

        var hsl = HslAdjustments()
        HslColor.entries.forEach { color ->
            val key = colorKey(color)
            val band = HslBand(
                hue = num("HueAdjustment$key")?.coerceIn(-100f, 100f) ?: 0f,
                saturation = num("SaturationAdjustment$key")?.coerceIn(-100f, 100f) ?: 0f,
                luminance = num("LuminanceAdjustment$key")?.coerceIn(-100f, 100f) ?: 0f
            )
            hsl = hsl.withBand(color, band)
        }

        val curve = ToneCurve(
            master = parseCurve(text, "ToneCurvePV2012") ?: IDENTITY_CURVE_POINTS,
            red = parseCurve(text, "ToneCurvePV2012Red") ?: IDENTITY_CURVE_POINTS,
            green = parseCurve(text, "ToneCurvePV2012Green") ?: IDENTITY_CURVE_POINTS,
            blue = parseCurve(text, "ToneCurvePV2012Blue") ?: IDENTITY_CURVE_POINTS
        )

        val params = EditParams(
            adjustments = adjustments,
            detail = detail,
            colorGrading = grading,
            hsl = hsl,
            toneCurve = curve
        )
        // 一个可识别的调色项都没有时视为无效文件
        val hasAnything = !adjustments.isNeutral || !detail.isNeutral || !grading.isNeutral ||
            !hsl.isNeutral || !curve.isIdentity
        return if (hasAnything) params else null
    }

    private fun colorKey(color: HslColor): String = when (color) {
        HslColor.RED -> "Red"
        HslColor.ORANGE -> "Orange"
        HslColor.YELLOW -> "Yellow"
        HslColor.GREEN -> "Green"
        HslColor.AQUA -> "Aqua"
        HslColor.BLUE -> "Blue"
        HslColor.PURPLE -> "Purple"
        HslColor.MAGENTA -> "Magenta"
    }

    /** 从 XMP 里取出某个曲线通道的点列表（0..255 → 0..1），不足 2 个点时返回 null */
    private fun parseCurve(text: String, element: String): List<CurvePoint>? {
        val block = Regex("<crs:$element[^>]*>(.*?)</crs:$element>", RegexOption.DOT_MATCHES_ALL)
            .find(text)?.groupValues?.get(1) ?: return null
        val points = ArrayList<CurvePoint>()
        LI_REGEX.findAll(block).forEach { m ->
            val raw = m.groupValues[1]
            val parts = raw.split(',')
            if (parts.size == 2) {
                val x = parts[0].trim().toFloatOrNull()
                val y = parts[1].trim().toFloatOrNull()
                if (x != null && y != null) {
                    points += CurvePoint((x / 255f).coerceIn(0f, 1f), (y / 255f).coerceIn(0f, 1f))
                }
            }
        }
        if (points.size < 2) return null
        val cleaned = ToneCurve.sanitize(points)
        return if (cleaned.size >= 2 && cleaned.any { kotlin.math.abs(it.x - it.y) > 0.002f }) cleaned else null
    }

    private val ATTR_REGEX = Regex("crs:([A-Za-z0-9_]+)\\s*=\\s*\"([^\"]*)\"")
    private val ELEMENT_REGEX = Regex("<crs:([A-Za-z0-9_]+)[^>]*>\\s*([^<]*?)\\s*</crs:\\1>")
    private val LI_REGEX = Regex("<rdf:li[^>]*>([^<]*)</rdf:li>")

    /** 给界面用的一句话摘要（不带异常） */
    fun describe(params: EditParams): String {
        val parts = ArrayList<String>()
        val adj = params.adjustments
        if (adj.exposure != 0f) parts += "曝光 ${"%.2f".format(adj.exposure / 50f)}EV"
        if (adj.contrast != 0f) parts += "对比 ${adj.contrast.roundToInt()}"
        if (!params.toneCurve.isIdentity) parts += "曲线"
        if (!params.hsl.isNeutral) parts += "HSL"
        if (!params.colorGrading.isNeutral) parts += "分级"
        if (!params.detail.isNeutral) parts += "细节"
        if (adj.grain > 0f) parts += "颗粒"
        if (adj.vignette > 0f) parts += "暗角"
        return if (parts.isEmpty()) "调色参数" else parts.joinToString(" / ")
    }
}
