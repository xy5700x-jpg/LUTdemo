package com.example.lutdemo.core.ai

import com.example.lutdemo.core.export.ExportSettings
import com.example.lutdemo.core.export.FileNameTemplate
import com.example.lutdemo.core.params.EditParams

/**
 * 批量 AI 修图的一次配置（纯数据，便于 JVM 单测与状态保存）。
 *
 * 与单张 AI 的差别：每张图都会**独立**跑一次分析，得到属于这张图自己的参数，
 * 再走本机全分辨率管线导出；不是把同一套参数套到多张图上（那是「批量导出」）。
 *
 * @param task          分析任务；CRITIQUE 不改参数，批量时自动回退为 AUTO
 * @param instruction   INSTRUCTION 任务下的自然语言指令
 * @param strength      AI 方案强度 0..1，0 等于不改，1 为完整方案
 * @param offlineOnly   只用离线统计顾问（零网络、零额度消耗）
 * @param everyVariant  STYLES 任务时把每套候选各导出一份（否则只用第一套）
 * @param neutralBase   以中性参数为基线叠加 AI 方案（false = 叠加在当前编辑参数上）
 */
data class AiBatchOptions(
    val task: AiTask = AiTask.AUTO,
    val instruction: String = "",
    val strength: Float = 1f,
    val offlineOnly: Boolean = false,
    val everyVariant: Boolean = false,
    val neutralBase: Boolean = true
) {
    /** 批量场景下真正会执行的任务 */
    val effectiveTask: AiTask
        get() = if (task == AiTask.CRITIQUE) AiTask.AUTO else task

    val strengthClamped: Float get() = strength.coerceIn(0f, 1f)
}

/** 批量 AI 的最终报告（用于 Snackbar / 状态栏展示） */
data class AiBatchReport(
    val total: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    /** 实际写出的文件数（每个候选各一份时会多于图片张数） */
    val exported: Int = 0,
    /** 走云端模型的图片张数 */
    val cloud: Int = 0,
    /** 用离线顾问兜底的图片张数 */
    val offline: Int = 0,
    /** 失败原因（最多保留 3 条，避免刷屏） */
    val errors: List<String> = emptyList()
) {
    fun message(cancelled: Boolean = false): String = buildString {
        append(if (cancelled) "AI 批量已取消：" else "AI 批量完成：")
        append("处理 ").append(done).append('/').append(total).append(" 张")
        append("，导出 ").append(exported).append(" 个文件")
        if (cloud > 0 || offline > 0) append("（云端 ").append(cloud).append(" / 离线 ").append(offline).append('）')
        if (failed > 0) append("，失败 ").append(failed).append(" 张")
        if (errors.isNotEmpty()) append("：").append(errors.first())
    }
}

/**
 * 批量 AI 的纯 Kotlin 编排规则：请求构造、是否走云端、方案选择、参数落地、命名与报告。
 *
 * 不依赖 Android / 网络 / Bitmap，因此整条决策链都能在 JVM 单测里覆盖；
 * 真正的图片加载、推理与导出由 ViewModel 按这里给出的规则执行。
 */
object AiBatchPlanner {

    /** 每套候选最多导出几份，避免一次任务产生过多文件 */
    const val MAX_VARIANTS = 3

    /** 是否需要调用云端（离线强制、未配 Key / 端点都走本地顾问） */
    fun needsCloud(config: AiConfig, options: AiBatchOptions): Boolean {
        if (options.offlineOnly) return false
        return when (config.provider) {
            AiProvider.GEMINI -> config.hasKey
            AiProvider.OPENAI_COMPATIBLE -> config.baseUrl.isNotBlank()
        }
    }

    /** 云端不可用 / 未配置时给用户的可读原因 */
    fun offlineReason(config: AiConfig, options: AiBatchOptions): String = when {
        options.offlineOnly -> "已选择仅离线顾问"
        config.provider == AiProvider.GEMINI -> "未配置 Gemini Key，已使用离线顾问"
        else -> "未配置兼容端点，已使用离线顾问"
    }

    /** 构造一次分析请求；批量场景不传「当前参数摘要」，避免把单张编辑状态带进每张图 */
    fun requestFor(
        options: AiBatchOptions,
        config: AiConfig,
        lutChoices: String,
        statsSummary: String = ""
    ): AiRequest = AiRequest(
        task = options.effectiveTask,
        instruction = options.instruction,
        config = config,
        lutChoices = lutChoices,
        currentSummary = "",
        statsSummary = statsSummary
    )

    /** 同一张图 + 同一配置 60 秒内复用分析结果，避免重复消耗免费额度 */
    fun cacheKey(
        uriKey: String,
        options: AiBatchOptions,
        config: AiConfig,
        baseHash: Int
    ): String = listOf(
        uriKey,
        options.effectiveTask.name,
        options.instruction.trim(),
        options.offlineOnly.toString(),
        config.provider.name,
        config.model,
        config.baseUrl,
        config.sendImage.toString(),
        baseHash.toString()
    ).joinToString("|")

    /** 每张图要落地的方案：默认第一套；STYLES + everyVariant 时最多 3 套 */
    fun variantsOf(result: AiResult, options: AiBatchOptions): List<AiVariant> {
        val variants = result.variants
        if (variants.isEmpty()) return emptyList()
        return if (options.everyVariant && options.effectiveTask == AiTask.STYLES) {
            variants.take(MAX_VARIANTS)
        } else listOf(variants.first())
    }

    /** 是否把方案名写进文件名后缀（多候选时防止互相覆盖） */
    fun needsVariantSuffix(options: AiBatchOptions, variantCount: Int): Boolean =
        options.everyVariant && variantCount > 1

    /** 把方案名安全地拼到命名模板后面 */
    fun settingsFor(
        settings: ExportSettings,
        variant: AiVariant,
        options: AiBatchOptions,
        variantCount: Int
    ): ExportSettings {
        if (!needsVariantSuffix(options, variantCount)) return settings
        val name = FileNameTemplate.sanitizeFileName(variant.name)
            .take(24)
            .ifBlank { "方案" }
        return settings.copy(fileNamePattern = settings.fileNamePattern + "_" + name)
    }

    /**
     * 导出序号：单方案按图片序号；多方案按「图片 × 候选」展开，
     * 保证同名模板里的 {seq} 也唯一。
     */
    fun seqOf(imageIndex: Int, variantIndex: Int, variantCount: Int): Int =
        if (variantCount > 1) imageIndex * variantCount + variantIndex + 1 else imageIndex + 1

    /** 以中性参数或当前参数为基线 */
    fun baseParams(options: AiBatchOptions, current: EditParams): EditParams =
        if (options.neutralBase) EditParams() else current

    /** 一套方案落地成导出用参数，并返回新的蒙版 id（多候选共用时不会撞号） */
    fun paramsFor(
        variant: AiVariant,
        base: EditParams,
        lutPath: String?,
        startMaskId: Long,
        options: AiBatchOptions
    ): AiApply.Outcome {
        val outcome = AiApply.build(variant, base, lutPath, startMaskId)
        val params = AiApply.blend(base, outcome.params, options.strengthClamped)
        return AiApply.Outcome(params, outcome.nextMaskId)
    }

    /** 错误信息压缩成一行，避免 Snackbar 被堆栈刷屏 */
    fun readableError(t: Throwable): String {
        val raw = (t.message ?: t.javaClass.simpleName ?: "未知错误")
            .replace('\n', ' ')
            .replace('\r', ' ')
            .trim()
        return raw.take(90).ifBlank { "未知错误" }
    }

    /** 设置面板 / 进度栏用的一行说明 */
    fun describe(options: AiBatchOptions, config: AiConfig): String = buildString {
        append(options.effectiveTask.label)
        if (options.effectiveTask == AiTask.INSTRUCTION && options.instruction.isNotBlank()) {
            append("·").append(options.instruction.trim().take(12))
        }
        append(" · ")
        append(
            when {
                options.offlineOnly -> "仅离线顾问"
                !needsCloud(config, options) -> "离线顾问（未配置服务）"
                config.provider == AiProvider.GEMINI -> "Gemini ${config.model}"
                else -> "OpenAI 兼容 ${config.model}" + if (!config.sendImage) "（纯文本）" else ""
            }
        )
        append(" · 强度 ").append((options.strengthClamped * 100).toInt()).append('%')
        if (options.everyVariant && options.effectiveTask == AiTask.STYLES) append(" · 每套候选各导出一份")
    }
}
