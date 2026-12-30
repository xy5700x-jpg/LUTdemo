package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 预设分享包：把预设 JSON 和对应的 `.cube` LUT 打包成一个 zip，
 * 发给别的设备后导入即可完整还原效果。
 *
 * 纯 JVM（java.util.zip），不依赖 Android，方便单元测试。
 */
object PresetPackage {

    const val ENTRY_PRESET = "preset.json"
    const val DIR_LUTS = "luts/"

    /** 解包结果：预设 + 可选的 LUT 文件名与内容 */
    class Unpacked(
        val params: EditParams,
        val lutName: String?,
        val lutBytes: ByteArray?
    )

    /** 打入 zip：preset.json + 可选的 luts/<文件名>.cube */
    fun pack(params: EditParams, lutName: String? = null, lutBytes: ByteArray? = null): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(ENTRY_PRESET))
            zip.write(PresetStore.encode(params).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            if (lutBytes != null && lutBytes.isNotEmpty()) {
                val safeName = sanitizeName(lutName ?: "lut.cube")
                zip.putNextEntry(ZipEntry(DIR_LUTS + safeName))
                zip.write(lutBytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /**
     * 解包：读取 preset.json 与第一个 luts/ 下的 .cube。
     *
     * @throws IllegalArgumentException 包里没有合法预设时
     */
    fun unpack(bytes: ByteArray): Unpacked {
        var presetText: String? = null
        var lutName: String? = null
        var lutBytes: ByteArray? = null
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry: ZipEntry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name
                if (name == ENTRY_PRESET) {
                    presetText = zip.readBytes().toString(Charsets.UTF_8)
                } else if (name.startsWith(DIR_LUTS) && name.endsWith(".cube", ignoreCase = true) && lutBytes == null) {
                    lutName = name.removePrefix(DIR_LUTS).substringAfterLast('/')
                    lutBytes = zip.readBytes()
                }
            }
        }
        val text = presetText ?: throw IllegalArgumentException("压缩包里没有 preset.json")
        val params = PresetStore.decode(text)
        return Unpacked(params, lutName, lutBytes)
    }

    private fun sanitizeName(name: String): String {
        val cleaned = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (cleaned.endsWith(".cube", ignoreCase = true)) cleaned else "$cleaned.cube"
    }
}

/** 命名快照：一份带名字和历史时间点的参数快照 */
@Serializable
data class Snapshot(
    val name: String,
    val createdAt: Long,
    val params: EditParams
)

/** 快照列表的持久化（files/snapshots.json） */
object SnapshotStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(list: List<Snapshot>): String = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Snapshot.serializer()), list)

    fun decode(text: String): List<Snapshot> =
        runCatching { json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Snapshot.serializer()), text) }
            .getOrDefault(emptyList())

    fun save(file: File, list: List<Snapshot>) {
        file.parentFile?.mkdirs()
        file.writeText(encode(list))
    }

    fun load(file: File): List<Snapshot> {
        if (!file.exists()) return emptyList()
        return runCatching { decode(file.readText()) }.getOrDefault(emptyList())
    }
}

/** 自动保存的草稿：上次编辑的图片 Uri 与参数 */
@Serializable
data class Draft(
    val imageUri: String,
    val params: EditParams,
    val savedAt: Long
)

/** 草稿持久化（files/draft.json） */
object DraftStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encode(draft: Draft): String = json.encodeToString(Draft.serializer(), draft)

    fun decode(text: String): Draft? = runCatching { json.decodeFromString(Draft.serializer(), text) }.getOrNull()

    fun save(file: File, draft: Draft) {
        file.parentFile?.mkdirs()
        file.writeText(encode(draft))
    }

    fun load(file: File): Draft? {
        if (!file.exists()) return null
        return runCatching { decode(file.readText()) }.getOrNull()
    }

    fun clear(file: File) {
        runCatching { if (file.exists()) file.delete() }
    }
}
