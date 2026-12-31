package com.example.lutdemo.core.edit

import com.example.lutdemo.core.params.EditParams
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 非破坏性编辑：以「步骤」而不是「最终参数」为单位记录编辑过程。
 *
 * 每一步保存一份完整参数快照（参数对象很小，几十步也只有几十 KB），
 * 因此可以跳到任意一步、修改某一步的参数、把整条历史导出成工程文件再重放。
 * 纯 Kotlin，不依赖 Android，便于 JVM 单测覆盖分支与容错。
 */

@Serializable
data class EditStep(
    /** 步骤名（来自触发它的工具 / 配方 / AI 方案） */
    val label: String = "调整",
    val params: EditParams = EditParams(),
    val time: Long = 0L
)

/** 可重放的工程文件：原图引用 + 完整步骤链 + 当前指针 */
@Serializable
data class EditProject(
    val version: Int = VERSION,
    val sourceUri: String = "",
    val sourceName: String = "",
    val steps: List<EditStep> = emptyList(),
    /** 当前停留在第几步（0..steps.size-1；-1 表示未选中） */
    val cursor: Int = -1,
    val savedAt: Long = 0L
) {
    companion object { const val VERSION = 1 }
}

object EditHistory {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    const val DEFAULT_LIMIT = 60

    /**
     * 记录新步骤：若当前不在链尾，先截断后面的分支（与常见编辑器的重做语义一致）。
     * 同名且时间间隔很短的步骤合并，避免拖滑块刷出几十步。
     */
    fun record(
        steps: List<EditStep>,
        cursor: Int,
        step: EditStep,
        limit: Int = DEFAULT_LIMIT,
        coalesceMs: Long = 450L
    ): Pair<List<EditStep>, Int> {
        val head = steps.take((cursor + 1).coerceIn(0, steps.size))
        val last = head.lastOrNull()
        val merged = if (last != null && last.label == step.label &&
            kotlin.math.abs(step.time - last.time) < coalesceMs
        ) {
            head.dropLast(1) + step.copy(time = last.time)
        } else {
            head + step
        }
        val trimmed = if (merged.size > limit) merged.takeLast(limit) else merged
        return trimmed to (trimmed.size - 1)
    }

    /** 跳到某一步（只移动指针，不删除后续步骤，可随时前进回来） */
    fun jump(steps: List<EditStep>, index: Int): Int =
        if (steps.isEmpty()) -1 else index.coerceIn(0, steps.size - 1)

    /** 当前步骤；空链返回中性参数 */
    fun current(steps: List<EditStep>, cursor: Int): EditStep? =
        steps.getOrNull(cursor.coerceIn(0, steps.size - 1))

    fun canUndo(cursor: Int): Boolean = cursor > 0
    fun canRedo(steps: List<EditStep>, cursor: Int): Boolean = cursor < steps.size - 1

    /** 导出成 JSON 文本 */
    fun encode(project: EditProject): String = json.encodeToString(project)

    /** 容错导入：字段缺失 / 版本更新 / 坏 JSON 都返回可诊断的结果 */
    fun decode(text: String): Result<EditProject> = runCatching {
        val project = json.decodeFromString<EditProject>(text)
        val steps = project.steps.take(DEFAULT_LIMIT)
        project.copy(
            version = EditProject.VERSION,
            steps = steps,
            cursor = project.cursor.coerceIn(-1, steps.size - 1)
        )
    }

    /** 用当前状态构造工程（供 UI / 服务导出） */
    fun projectOf(
        steps: List<EditStep>,
        cursor: Int,
        sourceUri: String,
        sourceName: String,
        now: Long = System.currentTimeMillis()
    ): EditProject = EditProject(
        steps = steps,
        cursor = jump(steps, cursor),
        sourceUri = sourceUri,
        sourceName = sourceName,
        savedAt = now
    )
}
