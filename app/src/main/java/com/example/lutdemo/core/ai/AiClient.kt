package com.example.lutdemo.core.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 文本推理后端：吃「提示词 + 可选预览图 base64」，吐模型纯文本 */
interface AiTextBackend {
    fun generate(prompt: String, imageBase64: String?, config: AiConfig, model: String): String
}

/** 带 HTTP 状态码的可读异常 */
class AiHttpException(val code: Int, private val detail: String) : IOException(detail) {
    val readable: String
        get() = when (code) {
            400 -> "请求格式错误或模型不支持图片：$detail"
            401, 403 -> "API Key 被拒绝：$detail"
            404 -> "模型/端点不存在：$detail"
            429 -> "额度已用完或触发限流：$detail"
            500, 502, 503 -> "服务端暂时不可用：$detail"
            else -> "HTTP $code：$detail"
        }

    /** 是否属于「换一个模型可能就好」的错误 */
    val isModelIssue: Boolean get() = code == 400 || code == 404
}

/**
 * Google AI Studio（Gemini）免费额度后端。
 * 请求体与官方 `generateContent` 一致，走 `inline_data` 传图。
 */
object GeminiBackend : AiTextBackend {

    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s"

    override fun generate(prompt: String, imageBase64: String?, config: AiConfig, model: String): String {
        val body = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", prompt) })
                        if (imageBase64 != null) {
                            add(buildJsonObject {
                                put("inline_data", buildJsonObject {
                                    put("mime_type", "image/jpeg")
                                    put("data", imageBase64)
                                })
                            })
                        }
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", config.temperature.toDouble())
                put("maxOutputTokens", 4096)
                put("responseMimeType", "application/json")
            })
        }.toString()

        val url = URL(String.format(ENDPOINT, model, config.apiKey.trim()))
        val text = post(url, body, emptyMap())
        val root = Json.parseToJsonElement(text).jsonObject
        val candidates = root["candidates"]?.jsonArray
            ?: throw IOException("Gemini 无返回内容（可能被安全策略拦截）")
        if (candidates.isEmpty()) throw IOException("Gemini 无返回内容")
        val parts = candidates[0].jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray
            ?: throw IOException("Gemini 返回格式异常")
        if (parts.isEmpty()) throw IOException("Gemini 返回为空")
        return parts[0].jsonObject["text"]?.jsonPrimitive?.content
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException("Gemini 返回为空")
    }
}

/**
 * 任意 OpenAI 兼容后端（Ollama / LM Studio / vLLM / 免费中转 / 自建网关）。
 *
 * 只依赖 `/chat/completions` 的 OpenAI 多模态 content 格式，
 * 因此不需要把 Key 交给第三方 SDK，也不联网上传原图（只传 1024px 预览）。
 */
object OpenAiCompatibleBackend : AiTextBackend {

    override fun generate(prompt: String, imageBase64: String?, config: AiConfig, model: String): String {
        val base = config.baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) throw IOException("请先填写 OpenAI 兼容端点地址")
        val url = URL(if (base.endsWith("/chat/completions")) base else "$base/chat/completions")
        val body = buildJsonObject {
            put("model", model)
            put("temperature", config.temperature.toDouble())
            put("stream", false)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", prompt)
                        })
                        if (imageBase64 != null) {
                            add(buildJsonObject {
                                put("type", "image_url")
                                put("image_url", buildJsonObject {
                                    put("url", "data:image/jpeg;base64,$imageBase64")
                                })
                            })
                        }
                    })
                })
            })
        }.toString()

        val headers = if (config.apiKey.isBlank()) emptyMap()
        else mapOf("Authorization" to "Bearer ${config.apiKey.trim()}")
        val text = post(url, body, headers)
        val root = Json.parseToJsonElement(text).jsonObject
        val choices = root["choices"]?.jsonArray
            ?: throw IOException("兼容端点返回格式异常（缺少 choices）")
        if (choices.isEmpty()) throw IOException("兼容端点无返回内容")
        val message = choices[0].jsonObject["message"]?.jsonObject
            ?: throw IOException("兼容端点返回格式异常（缺少 message）")
        val content = message["content"]
            ?: throw IOException("兼容端点返回为空")
        return when (content) {
            is kotlinx.serialization.json.JsonPrimitive -> content.content
            is JsonObject -> throw IOException("兼容端点返回格式异常")
            else -> content.jsonArray.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
                ?: throw IOException("兼容端点返回为空")
        }
    }
}

/** 通用 POST：返回响应文本，非 2xx 抛 [AiHttpException] */
private fun post(url: URL, body: String, headers: Map<String, String>): String {
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 90_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
    }
    try {
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw AiHttpException(code, extractError(text))
        return text
    } finally {
        connection.disconnect()
    }
}

/** 从错误响应里抽出可读信息（额度 / Key / 模型问题最常见） */
private fun extractError(response: String): String = runCatching {
    val root = Json.parseToJsonElement(response).jsonObject
    val error = root["error"]
    when {
        error is JsonObject -> error["message"]?.jsonPrimitive?.content.orEmpty()
        else -> error?.jsonPrimitive?.content.orEmpty()
    }
}.getOrDefault("").ifBlank { response.take(240) }

/** 按提供方选择后端与候选模型 */
object AiBackends {
    val GEMINI_FALLBACKS: List<String> = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash")

    fun backend(config: AiConfig): AiTextBackend = when (config.provider) {
        AiProvider.GEMINI -> GeminiBackend
        AiProvider.OPENAI_COMPATIBLE -> OpenAiCompatibleBackend
    }

    /** 自定义模型优先，其后补官方回退（仅 Gemini） */
    fun models(config: AiConfig): List<String> {
        val custom = config.model.trim()
        return when (config.provider) {
            AiProvider.OPENAI_COMPATIBLE -> listOf(custom.ifBlank { "llava" })
            AiProvider.GEMINI -> (listOf(custom).filter { it.isNotEmpty() } + GEMINI_FALLBACKS).distinct()
        }
    }
}
