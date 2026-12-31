package com.example.lutdemo.core.ai

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 历史列表的序列化容器（SharedPreferences 里存成一个 JSON 字符串） */
@Serializable
private data class AiHistoryBlob(val entries: List<AiHistoryEntry> = emptyList())

/**
 * AI 建议历史：最近 12 套方案存本机，可随时重新套用（换图也能用）。
 * 只存参数，不存图片、不存 Key。
 */
object AiHistoryStore {

    const val MAX_ENTRIES = 12
    private const val PREF = "ai_settings"
    private const val KEY = "ai_history_v2"
    private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(context: Context): List<AiHistoryEntry> = decode(
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, null).orEmpty()
    )

    fun save(context: Context, entries: List<AiHistoryEntry>) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, encode(entries))
            .apply()
    }

    /** 追加并把条数夹到上限；同 id 去重（最新的排最前） */
    fun add(context: Context, entry: AiHistoryEntry): List<AiHistoryEntry> {
        val next = (listOf(entry) + load(context).filter { it.id != entry.id })
            .take(MAX_ENTRIES)
        save(context, next)
        return next
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }

    fun encode(entries: List<AiHistoryEntry>): String =
        JSON.encodeToString(AiHistoryBlob.serializer(), AiHistoryBlob(entries.take(MAX_ENTRIES)))

    fun decode(text: String): List<AiHistoryEntry> {
        if (text.isBlank()) return emptyList()
        return runCatching { JSON.decodeFromString(AiHistoryBlob.serializer(), text).entries }
            .getOrDefault(emptyList())
    }

    /** 把一次结果转成历史条目（多候选时逐条存） */
    fun fromResult(result: AiResult, instruction: String, startId: Long, now: Long): List<AiHistoryEntry> =
        result.variants.mapIndexed { index, variant ->
            AiHistoryEntry(
                id = startId + index,
                time = now,
                task = result.task,
                instruction = instruction.take(80),
                model = result.model,
                offline = result.offline,
                variant = variant
            )
        }
}
