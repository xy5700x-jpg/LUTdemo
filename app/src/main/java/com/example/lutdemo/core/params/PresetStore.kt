package com.example.lutdemo.core.params

import kotlinx.serialization.json.Json
import java.io.File

/**
 * 预设存取：把 [EditParams] 序列化成 JSON 文本 / 文件。
 *
 * 之所以用 JSON 而不是 Parcelable，是为了让预设可以跨版本、跨设备导入导出，
 * 也方便后续接入"预设市场"之类的功能。
 */
object PresetStore {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** 序列化成 JSON 字符串 */
    fun encode(params: EditParams): String = json.encodeToString(EditParams.serializer(), params)

    /** 从 JSON 字符串还原；格式错误时抛异常 */
    fun decode(text: String): EditParams = json.decodeFromString(EditParams.serializer(), text)

    /** 写入文件（覆盖） */
    fun save(file: File, params: EditParams) {
        file.parentFile?.mkdirs()
        file.writeText(encode(params))
    }

    /** 从文件读取；文件不存在或内容损坏时返回 null */
    fun load(file: File): EditParams? {
        if (!file.exists()) return null
        return runCatching { decode(file.readText()) }.getOrNull()
    }

    /** 默认预设文件：files/preset.json */
    fun defaultFile(dir: File): File = File(dir, "preset.json")
}
