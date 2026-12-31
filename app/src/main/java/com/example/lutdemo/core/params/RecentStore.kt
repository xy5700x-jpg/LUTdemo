package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** 最近编辑记录：图片 Uri + 文件名 + 时间 + 当时的参数（方便一键回到上次的效果） */
@Serializable
data class RecentEdit(
    val uri: String,
    val name: String,
    val editedAt: Long,
    val params: EditParams = EditParams()
)

/** 最近编辑列表持久化（files/recent.json，最多 8 条） */
object RecentStore {

    const val MAX_ITEMS = 8

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encode(list: List<RecentEdit>): String =
        json.encodeToString(ListSerializer(RecentEdit.serializer()), list)

    fun decode(text: String): List<RecentEdit> =
        runCatching { json.decodeFromString(ListSerializer(RecentEdit.serializer()), text) }
            .getOrDefault(emptyList())

    fun save(file: File, list: List<RecentEdit>) {
        file.parentFile?.mkdirs()
        file.writeText(encode(list))
    }

    fun load(file: File): List<RecentEdit> {
        if (!file.exists()) return emptyList()
        return runCatching { decode(file.readText()) }.getOrDefault(emptyList())
    }

    /** 加入一条记录：同 Uri 去重并置顶，超出上限截断 */
    fun upsert(list: List<RecentEdit>, item: RecentEdit): List<RecentEdit> {
        val merged = listOf(item) + list.filterNot { it.uri == item.uri }
        return merged.take(MAX_ITEMS)
    }
}
