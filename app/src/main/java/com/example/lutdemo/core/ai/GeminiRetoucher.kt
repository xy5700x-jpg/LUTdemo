package com.example.lutdemo.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.example.lutdemo.core.lut.BuiltInLuts
import com.example.lutdemo.core.params.Adjustments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** AI 给出的修图建议 */
data class AiSuggestion(
    /** 画面描述，例如「室内暖光人像」 */
    val scene: String,
    /** 一句话修图思路 */
    val summary: String,
    /** 推荐的内置 LUT id（对应 [com.example.lutdemo.core.lut.BuiltInLuts]），null 表示不套 LUT */
    val lutId: String?,
    /** 推荐的调色参数 */
    val adjustments: Adjustments,
    /** 实际使用的模型名 */
    val model: String
)

/** Gemini API Key 的本地存储（SharedPreferences，不上传任何地方） */
object AiKeyStore {

    private const val PREF = "ai_settings"
    private const val KEY = "gemini_api_key"

    fun get(context: Context): String? = context
        .getSharedPreferences(PREF, Context.MODE_PRIVATE)
        .getString(KEY, null)
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

    fun save(context: Context, key: String) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, key.trim())
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY)
            .apply()
    }
}

/**
 * Gemini 免费额度修图助手。
 *
 * 做法：把预览图压到 768px 的 JPEG → base64 → 让模型看画面并**只返回 JSON**
 * （场景、思路、推荐 LUT、六个调色参数），App 拿到后直接套到管线上。
 *
 * 免费额度参考（Google AI Studio 的 free tier）：每天上千次请求，
 * 每月修 20 张属于杯水车薪，正常不用担心超额。
 */
object GeminiRetoucher {

    /** 依次尝试的模型，前一个不可用（404/已下线）时自动换下一个 */
    private val MODELS = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash")

    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s"

    /** 内置 LUT 清单（动态生成，脚本新增风格后 AI 也能直接推荐） */
    private val LUT_CHOICES: String = BuiltInLuts.ALL.joinToString(" | ") {
        "${it.id}（${it.name}：${it.subtitle}）"
    }

    private val PROMPT: String = """
你是资深摄影师兼修图师。请分析这张照片（主体、光线、影调、色调、主要问题），
给出可以直接喂给图像处理管线的调色参数。

只输出 JSON，不要 markdown 代码块，不要任何解释文字，格式：
{
  "scene": "一句话描述画面（不超过 20 字）",
  "summary": "一句话说明修图思路（不超过 30 字）",
  "lut": 从下列 id 中选一个最合适的，或 "none"：
$LUT_CHOICES
  "exposure": -100 到 100（相当于 -2 到 +2 EV）,
  "brightness": -100 到 100,
  "contrast": -100 到 100,
  "highlights": -100 到 100（负值压高光，正值提亮）,
  "shadows": -100 到 100（正值提亮暗部）,
  "whites": -100 到 100,
  "blacks": -100 到 100,
  "saturation": -100 到 100,
  "vibrance": -100 到 100（自然饱和度，优先作用在低饱和区域）,
  "temperature": -100 到 100（正数偏暖）,
  "tint": -100 到 100（正数偏品红）,
  "vignette": 0 到 100,
  "grain": 0 到 100（胶片颗粒，没有胶片感需求时给 0）
}

判断原则：人像优先保肤色（如 portra_warm、kodak_400）；夜景可用 cinematic_blue、cinestill_800t、neon_night；
食物提高饱和与暖度；逆光/灰雾提对比与暗部；雪景/海边可 bright_airy、seaside_blue；
情绪化街拍可用 teal_orange、hk_retro；黑白质感场景用 bw_contrast、bw_soft、bw_selenium。
参数要保守，避免过曝。不要输出 curve / hsl / 分离色调，客户端会把曲线与混色保持为当前值。
"""

    /** 一次分析请求；失败抛异常，消息可直接展示给用户 */
    suspend fun analyze(apiKey: String, bitmap: Bitmap): AiSuggestion = withContext(Dispatchers.IO) {
        val jpegBase64 = encodeBase64(bitmap)
        var lastError: Exception? = null
        for (model in MODELS) {
            try {
                val text = request(model, apiKey, jpegBase64)
                return@withContext parse(text, model)
            } catch (e: HttpError) {
                // 404/400 常见于模型名已下线，换下一个；其余错误（Key 错、超额度）直接抛出
                if (e.code == 404 || e.code == 400) {
                    lastError = e
                    continue
                }
                throw IllegalStateException(e.readableMessage(), e)
            }
        }
        throw IllegalStateException(
            "没有可用的 Gemini 模型：" + (lastError?.message ?: "未知原因"),
            lastError
        )
    }

    /**
     * 生成「给 AI 看」的缩略图并 base64。
     *
     * 注意：这张图**只用于让模型看懂画面**，模型只回参数（数字），
     * 真正出图仍然用原始全分辨率照片在本机处理，所以这里压小不会影响成片画质。
     * 1024px / 质量 92 比 768px 能多看清一层细节，请求体仍在 200KB 级别。
     */
    private fun encodeBase64(bitmap: Bitmap): String {
        val maxSide = 1024
        val scale = maxSide.toFloat() / maxOf(bitmap.width, bitmap.height)
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val bytes = ByteArrayOutputStream().use { out ->
            target.compress(Bitmap.CompressFormat.JPEG, 92, out)
            out.toByteArray()
        }
        if (target !== bitmap) target.recycle()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    /** 发一次请求，返回模型输出的纯文本 */
    private fun request(model: String, apiKey: String, jpegBase64: String): String {
        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(JSONObject().put("text", PROMPT.trimIndent()))
                            .put(
                                JSONObject().put(
                                    "inline_data",
                                    JSONObject()
                                        .put("mime_type", "image/jpeg")
                                        .put("data", jpegBase64)
                                )
                            )
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.3)
                    .put("responseMimeType", "application/json")
            )
        }.toString()

        val url = URL(String.format(ENDPOINT, model, apiKey))
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw HttpError(code, extractError(text))
            }
            return extractText(text)
        } finally {
            connection.disconnect()
        }
    }

    /** 从响应里取出 candidates[0].content.parts[0].text */
    private fun extractText(response: String): String {
        val root = JSONObject(response)
        val candidates = root.optJSONArray("candidates")
            ?: throw IOException("Gemini 无返回内容（可能被安全策略拦截）")
        if (candidates.length() == 0) throw IOException("Gemini 无返回内容")
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw IOException("Gemini 返回格式异常")
        if (parts.length() == 0) throw IOException("Gemini 返回为空")
        return parts.getJSONObject(0).optString("text").ifBlank {
            throw IOException("Gemini 返回为空")
        }
    }

    /** 把模型输出解析成 [AiSuggestion]，容忍 ```json 包裹 */
    private fun parse(raw: String, model: String): AiSuggestion {
        val json = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(json)
        val lutId = obj.optString("lut", "none").trim().let { id ->
            if (id.isEmpty() || id.equals("none", true)) null else id
        }
        return AiSuggestion(
            scene = obj.optString("scene", "").trim(),
            summary = obj.optString("summary", "").trim().ifEmpty { "已按画面自动调色" },
            lutId = lutId,
            adjustments = Adjustments(
                brightness = clamp100(obj.optDouble("brightness", 0.0)),
                exposure = clamp100(obj.optDouble("exposure", 0.0)),
                contrast = clamp100(obj.optDouble("contrast", 0.0)),
                highlights = clamp100(obj.optDouble("highlights", 0.0)),
                shadows = clamp100(obj.optDouble("shadows", 0.0)),
                whites = clamp100(obj.optDouble("whites", 0.0)),
                blacks = clamp100(obj.optDouble("blacks", 0.0)),
                saturation = clamp100(obj.optDouble("saturation", 0.0)),
                vibrance = clamp100(obj.optDouble("vibrance", 0.0)),
                temperature = clamp100(obj.optDouble("temperature", 0.0)),
                tint = clamp100(obj.optDouble("tint", 0.0)),
                vignette = clamp100(obj.optDouble("vignette", 0.0)).coerceAtLeast(0f),
                grain = clamp100(obj.optDouble("grain", 0.0)).coerceAtLeast(0f),
                grainSize = clamp100(obj.optDouble("grainSize", 35.0)).coerceIn(0f, 100f)
            ),
            model = model
        )
    }

    private fun clamp100(value: Double): Float =
        value.coerceIn(-100.0, 100.0).toFloat()

    /** 从错误响应里抽出可读信息（额度/Key 问题最常见） */
    private fun extractError(response: String): String = runCatching {
        JSONObject(response).getJSONObject("error").optString("message")
    }.getOrDefault("").ifBlank { response.take(200) }

    private class HttpError(val code: Int, private val detail: String) : IOException(detail) {
        fun readableMessage(): String = when (code) {
            400 -> "Key 无效或请求格式错误：$detail"
            401, 403 -> "API Key 被拒绝：$detail"
            429 -> "免费额度已用完，稍后再试：$detail"
            else -> "HTTP $code：$detail"
        }
    }
}
