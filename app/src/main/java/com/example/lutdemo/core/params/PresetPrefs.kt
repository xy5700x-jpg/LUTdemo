package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** LUT 画廊的偏好：收藏与最近使用（按内置风格 id 记录） */
@Serializable
data class PresetPrefs(
    val favoriteLutIds: List<String> = emptyList(),
    val recentLutIds: List<String> = emptyList()
) {
    fun toggleFavorite(id: String): PresetPrefs =
        if (id in favoriteLutIds) copy(favoriteLutIds = favoriteLutIds - id)
        else copy(favoriteLutIds = listOf(id) + favoriteLutIds)

    fun touchRecent(id: String, limit: Int = 12): PresetPrefs =
        copy(recentLutIds = (listOf(id) + recentLutIds.filterNot { it == id }).take(limit))
}

/** 持久化到 files/preset_prefs.json */
object PresetPrefsStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(prefs: PresetPrefs): String = json.encodeToString(PresetPrefs.serializer(), prefs)

    fun decode(text: String): PresetPrefs =
        runCatching { json.decodeFromString(PresetPrefs.serializer(), text) }.getOrDefault(PresetPrefs())

    fun save(file: File, prefs: PresetPrefs) {
        file.parentFile?.mkdirs()
        file.writeText(encode(prefs))
    }

    fun load(file: File): PresetPrefs {
        if (!file.exists()) return PresetPrefs()
        return runCatching { decode(file.readText()) }.getOrDefault(PresetPrefs())
    }
}
