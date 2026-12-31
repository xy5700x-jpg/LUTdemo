package com.example.lutdemo.core.ai

import android.content.Context
import kotlinx.serialization.json.Json

/**
 * AI 服务配置 / Key 的本机存储。
 *
 * 兼容 v2.5 及以前存在 `ai_settings / gemini_api_key` 里的旧 Key：
 * 首次加载时自动迁移为 [AiConfig]，用户无需重新填写。
 * Key 只保存在应用私有 SharedPreferences，不随预设 / XMP / .cube 导出。
 */
object AiConfigStore {

    private const val PREF = "ai_settings"
    private const val LEGACY_KEY = "gemini_api_key"
    private const val CONFIG_KEY = "ai_config_v2"

    private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(context: Context): AiConfig {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val saved = sp.getString(CONFIG_KEY, null)
        if (!saved.isNullOrBlank()) {
            runCatching { return JSON.decodeFromString(AiConfig.serializer(), saved) }
        }
        val legacy = sp.getString(LEGACY_KEY, null)?.trim().orEmpty()
        if (legacy.isNotEmpty()) {
            val config = AiConfig(apiKey = legacy)
            save(context, config)
            return config
        }
        return AiConfig()
    }

    fun save(context: Context, config: AiConfig) {
        val normalized = config.copy(
            apiKey = config.apiKey.trim(),
            model = config.model.trim(),
            baseUrl = config.baseUrl.trim(),
            temperature = config.temperature.coerceIn(0f, 1f)
        )
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(CONFIG_KEY, JSON.encodeToString(AiConfig.serializer(), normalized))
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .remove(CONFIG_KEY)
            .remove(LEGACY_KEY)
            .apply()
    }

    /** 编解码（供 JVM 单测） */
    fun encode(config: AiConfig): String = JSON.encodeToString(AiConfig.serializer(), config)

    fun decode(text: String): AiConfig = JSON.decodeFromString(AiConfig.serializer(), text)
}
