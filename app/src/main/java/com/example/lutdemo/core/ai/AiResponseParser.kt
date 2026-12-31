package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.CropRect
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.FilmEffects
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.core.params.LocalAdjustments
import com.example.lutdemo.core.params.SplitTone
import com.example.lutdemo.core.params.ToneCurve
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * 把模型输出解析成 [AiResult]。
 *
 * 容错目标：markdown 代码块、前后解释文字、字符串型数字、缺字段、字段类型不对、
 * 旧版「顶层单方案」格式、单方案却写成对象、空数组 / null 等。
 * 所有数值都会被夹到合法范围，模型再怎么胡说也不会把参数写炸。
 */
object AiResponseParser {

    private val LENIENT = Json { isLenient = true }

    fun parse(raw: String, task: AiTask, model: String): AiResult {
        val text = extractJsonObject(raw)
        val root = LENIENT.parseToJsonElement(text).jsonObject
        val variantsRaw = root["variants"]
        val elements: List<JsonObject> = when (variantsRaw) {
            is JsonArray -> variantsRaw.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(variantsRaw)
            else -> emptyList()
        }
        val variants = if (elements.isEmpty() && task != AiTask.CRITIQUE) {
            // 兼容旧版：模型直接把参数写在顶层
            listOf(parseVariant(root, root.string("scene"))).filter { it.hasContent }
        } else {
            elements.map { parseVariant(it, root.string("scene")) }
        }
        return AiResult(
            task = task,
            variants = variants.take(4),
            critique = root.string("critique").ifBlank { variants.firstOrNull()?.summary.orEmpty() },
            model = model
        )
    }

    /**
     * 从任意文本里抠出第一个完整 JSON 对象。
     * 用大括号配平（跳过字符串内的括号），比正则更抗模型夹带解释文字。
     */
    fun extractJsonObject(raw: String): String {
        var text = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = text.indexOf('{')
        if (start < 0) throw IllegalArgumentException("AI 返回里没有 JSON 对象")
        text = text.substring(start)
        var depth = 0
        var inString = false
        var escaped = false
        for (i in text.indices) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inString) {
                when (c) {
                    '\\' -> escaped = true
                    '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return text.substring(0, i + 1)
                }
            }
        }
        throw IllegalArgumentException("AI 返回的 JSON 不完整")
    }

    private fun parseVariant(v: JsonObject, rootScene: String): AiVariant {
        val subjectObj = v["subject"] as? JsonObject
        val subject = if (subjectObj == null || subjectObj.isEmpty()) null else {
            val box = numbers(subjectObj["box"])
            val local = LocalAdjustments(
                exposure = num(subjectObj, "exposure"),
                contrast = num(subjectObj, "contrast"),
                temperature = num(subjectObj, "temperature"),
                tint = num(subjectObj, "tint"),
                saturation = num(subjectObj, "saturation"),
                vibrance = num(subjectObj, "vibrance")
            )
            if (box.size >= 4 && !local.isNeutral) {
                val hint = AiSubjectHint(
                    left = box[0], top = box[1], right = box[2], bottom = box[3],
                    invert = bool(subjectObj["invert"]),
                    label = subjectObj.string("label").ifBlank { "主体" },
                    adjustments = local
                ).sanitized()
                // 太小 / 反向的框不值得生成蒙版，避免模型给个噪点框就改画面
                hint.takeIf {
                    it.isValid && it.right - it.left > 0.05f && it.bottom - it.top > 0.05f
                }
            } else null
        }
        val crop = numbers(v["crop"]).takeIf { it.size >= 4 }?.let {
            CropRect(it[0], it[1], it[2], it[3]).sanitized()
        }?.takeIf { !it.isFullFrame }
        val curve = (v["curve"] as? JsonArray)
            ?.mapNotNull { pair ->
                val p = numbers(pair)
                if (p.size >= 2) CurvePoint(p[0].coerceIn(0f, 1f), p[1].coerceIn(0f, 1f)) else null
            }
            ?.takeIf { it.size >= 2 }
            ?.let { ToneCurve.sanitize(it) }
            .orEmpty()
        val detailObj = v["detail"] as? JsonObject
        return AiVariant(
            name = v.string("name").ifBlank { "标准" }.take(24),
            scene = v.string("scene").ifBlank { rootScene }.take(40),
            summary = v.string("summary").take(80),
            lutId = v.string("lut").trim().let { id ->
                if (id.isEmpty() || id.equals("none", true) || id.equals("null", true)) null else id
            },
            lutStrength = (num(v, "lutStrength", 90.0) / 100.0).coerceIn(0.0, 1.0).toFloat(),
            adjustments = Adjustments(
                brightness = num(v, "brightness").coerceIn(-100f, 100f),
                exposure = num(v, "exposure").coerceIn(-100f, 100f),
                contrast = num(v, "contrast").coerceIn(-100f, 100f),
                highlights = num(v, "highlights").coerceIn(-100f, 100f),
                shadows = num(v, "shadows").coerceIn(-100f, 100f),
                whites = num(v, "whites").coerceIn(-100f, 100f),
                blacks = num(v, "blacks").coerceIn(-100f, 100f),
                temperature = num(v, "temperature").coerceIn(-100f, 100f),
                tint = num(v, "tint").coerceIn(-100f, 100f),
                vibrance = num(v, "vibrance").coerceIn(-100f, 100f),
                saturation = num(v, "saturation").coerceIn(-100f, 100f),
                vignette = num(v, "vignette").coerceIn(0f, 100f),
                grain = num(v, "grain").coerceIn(0f, 100f),
                grainSize = num(v, "grainSize", 35.0).coerceIn(0f, 100f)
            ),
            curve = curve,
            hsl = parseHsl(v["hsl"] as? JsonObject),
            colorGrading = parseGrading(v["grading"] as? JsonObject),
            detail = DetailAdjustments(
                sharpen = detailObj?.let { num(it, "sharpen") }?.coerceIn(0f, 100f) ?: 0f,
                clarity = detailObj?.let { num(it, "clarity") }?.coerceIn(-100f, 100f) ?: 0f,
                dehaze = detailObj?.let { num(it, "dehaze") }?.coerceIn(-100f, 100f) ?: 0f,
                denoise = detailObj?.let { num(it, "denoise") }?.coerceIn(0f, 100f) ?: 0f,
                texture = detailObj?.let { num(it, "texture") }?.coerceIn(-100f, 100f) ?: 0f
            ),
            film = parseFilm(v["film"] as? JsonObject),
            straighten = num(v, "straighten").coerceIn(-45f, 45f),
            crop = crop,
            subject = subject,
            confidence = (num(v, "confidence", 80.0) / 100.0).coerceIn(0.0, 1.0).toFloat()
        )
    }

    private val AiVariant.hasContent: Boolean
        get() = summary.isNotBlank() || !adjustments.isNeutral || lutId != null ||
            curve.isNotEmpty() || !hsl.isNeutral || !colorGrading.isNeutral ||
            !detail.isNeutral || !film.isNeutral || subject != null || crop != null

    private val HSL_KEYS = listOf(
        "red" to HslColor.RED, "orange" to HslColor.ORANGE, "yellow" to HslColor.YELLOW,
        "green" to HslColor.GREEN, "aqua" to HslColor.AQUA, "blue" to HslColor.BLUE,
        "purple" to HslColor.PURPLE, "magenta" to HslColor.MAGENTA
    )

    private fun parseHsl(src: JsonObject?): HslAdjustments {
        if (src == null) return HslAdjustments()
        var result = HslAdjustments()
        for ((key, color) in HSL_KEYS) {
            val band = src[key] as? JsonObject ?: continue
            result = result.withBand(
                color,
                HslBand(
                    hue = longKey(band, "h", "hue").coerceIn(-100f, 100f),
                    saturation = longKey(band, "s", "saturation").coerceIn(-100f, 100f),
                    luminance = longKey(band, "l", "luminance").coerceIn(-100f, 100f)
                )
            )
        }
        return result
    }

    private fun parseGrading(src: JsonObject?): ColorGrading {
        if (src == null) return ColorGrading()
        fun tone(key: String): SplitTone {
            val p = numbers(src[key])
            if (p.size < 2) return SplitTone()
            return SplitTone(hue = p[0].coerceIn(0f, 360f), saturation = p[1].coerceIn(0f, 100f))
        }
        return ColorGrading(
            shadows = tone("shadows"),
            midtones = tone("midtones"),
            highlights = tone("highlights"),
            balance = num(src, "balance").coerceIn(-100f, 100f)
        )
    }

    private fun parseFilm(src: JsonObject?): FilmEffects {
        if (src == null) return FilmEffects()
        return FilmEffects(
            glow = num(src, "glow").coerceIn(0f, 100f),
            lightLeak = num(src, "lightLeak").coerceIn(0f, 100f),
            softFocus = num(src, "softFocus").coerceIn(0f, 100f),
            chroma = num(src, "chroma").coerceIn(0f, 100f)
        )
    }

    // ------------------------------------------------------------ 宽松取值工具

    private fun JsonObject.string(key: String): String = (get(key) as? JsonPrimitive)
        ?.takeIf { it.isString }?.content?.trim().orEmpty()

    /** 数字、数字字符串、"35%" 之类都能读；缺失/非法返回默认值 */
    private fun num(src: JsonObject, key: String, default: Double = 0.0): Float =
        (src[key] as? JsonPrimitive)?.doubleValue()?.toFloat() ?: default.toFloat()

    private fun longKey(src: JsonObject, short: String, long: String): Float =
        (src[short] ?: src[long])?.let { (it as? JsonPrimitive)?.doubleValue()?.toFloat() } ?: 0f

    private fun JsonPrimitive.doubleValue(): Double? =
        content.trim().removeSuffix("%").trim().toDoubleOrNull()

    private fun numbers(element: JsonElement?): List<Float> = (element as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.doubleValue()?.toFloat() }
        .orEmpty()

    private fun bool(element: JsonElement?): Boolean = when (element) {
        is JsonPrimitive -> element.content.equals("true", true) || element.content == "1"
        else -> false
    }
}
