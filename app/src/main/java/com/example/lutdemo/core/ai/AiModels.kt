package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.CropRect
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.FilmEffects
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.LocalAdjustments
import kotlinx.serialization.Serializable

/** AI 任务类型：决定提示词与返回结构 */
@Serializable
enum class AiTask(val label: String) {
    /** 一键自动修图：单方案，参数保守 */
    AUTO("自动修图"),
    /** 按自然语言指令修图 */
    INSTRUCTION("指令修图"),
    /** 一次给出 3 套不同风格候选 */
    STYLES("风格候选"),
    /** 看图 + 看当前参数，给出文字点评与改进建议（不改参数） */
    CRITIQUE("参数点评")
}

/** 推理服务提供方 */
@Serializable
enum class AiProvider(val label: String) {
    /** Google AI Studio 免费额度 */
    GEMINI("Gemini"),
    /** 任意 OpenAI 兼容端点：国内大模型 / 本地 Ollama / LM Studio / 自建网关等 */
    OPENAI_COMPATIBLE("国内/兼容端点")
}

/**
 * AI 服务配置，全部存本机 SharedPreferences，不随预设导出。
 *
 * @param baseUrl OpenAI 兼容端点根地址，例如 `http://10.0.2.2:11434/v1`；
 *                留空时使用官方 Gemini 地址（仅 GEMINI 有效）
 * @param sendImage 是否上传预览图。纯文本模型（如 deepseek-chat）置 false：
 *                不传图，改为在提示词里附画面统计摘要（旧配置缺省为 true）
 */
@Serializable
data class AiConfig(
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val model: String = "gemini-2.5-flash",
    val baseUrl: String = "",
    val temperature: Float = 0.3f,
    val sendImage: Boolean = true
) {
    val hasKey: Boolean get() = apiKey.isNotBlank()
}

/**
 * AI 给出的「主体」建议：归一化框 + 该区域要做的局部调整。
 *
 * 坐标 0..1 相对整图，客户端据此生成一个径向蒙版（不是像素级分割），
 * 因此不依赖端侧分割模型，也不会把 AI 输出直接写进画面。
 */
@Serializable
data class AiSubjectHint(
    val left: Float = 0.25f,
    val top: Float = 0.2f,
    val right: Float = 0.75f,
    val bottom: Float = 0.85f,
    /** true 表示作用在主体之外（例如只压暗背景） */
    val invert: Boolean = false,
    val label: String = "主体",
    val adjustments: LocalAdjustments = LocalAdjustments()
) {
    /** 框是否合法且足够大 */
    val isValid: Boolean
        get() = right > left + 0.02f && bottom > top + 0.02f &&
            left >= 0f && top >= 0f && right <= 1f && bottom <= 1f

    fun sanitized(): AiSubjectHint = copy(
        left = left.coerceIn(0f, 0.98f),
        top = top.coerceIn(0f, 0.98f),
        right = right.coerceIn(left + 0.02f, 1f).coerceIn(0.02f, 1f),
        bottom = bottom.coerceIn(top + 0.02f, 1f).coerceIn(0.02f, 1f)
    )
}

/**
 * 一套完整的 AI 修图方案：覆盖「全局参数 → 曲线 → 混色 → 分级 → 细节 → 胶片 → 几何 → 局部」。
 *
 * 所有字段都是客户端参数（不是像素），因此 AI 只负责「给建议」，
 * 真正的成像仍由本机浮点调色管线完成，画质与无损链路完全不受影响。
 */
@Serializable
data class AiVariant(
    val name: String = "标准",
    /** 画面描述 */
    val scene: String = "",
    /** 一句话修图思路 */
    val summary: String = "",
    /** 推荐内置 LUT id，null 表示不套 LUT */
    val lutId: String? = null,
    /** LUT 强度 0..1 */
    val lutStrength: Float = 0.9f,
    val adjustments: Adjustments = Adjustments(),
    /** RGB 主曲线控制点（归一化 0..1），空表示恒等曲线 */
    val curve: List<CurvePoint> = emptyList(),
    val hsl: HslAdjustments = HslAdjustments(),
    val colorGrading: ColorGrading = ColorGrading(),
    val detail: DetailAdjustments = DetailAdjustments(),
    val film: FilmEffects = FilmEffects(),
    /** 建议拉直角度 -45..45；0 表示不动 */
    val straighten: Float = 0f,
    /** 建议裁剪框；null 表示不动 */
    val crop: CropRect? = null,
    /** 主体感知局部调整；null 表示不加蒙版 */
    val subject: AiSubjectHint? = null,
    /** 模型自评置信度 0..1，仅用于 UI 展示 */
    val confidence: Float = 0.8f
)

/** 一次 AI 调用的完整结果 */
@Serializable
data class AiResult(
    val task: AiTask = AiTask.AUTO,
    val variants: List<AiVariant> = emptyList(),
    /** CRITIQUE 的文字点评，或整体说明 */
    val critique: String = "",
    /** 实际使用的模型名（离线顾问为 "local"） */
    val model: String = "",
    /** 是否由离线兜底产生 */
    val offline: Boolean = false
)

/** 一条历史建议（存本机，可随时重新套用） */
@Serializable
data class AiHistoryEntry(
    val id: Long = 0L,
    val time: Long = 0L,
    val task: AiTask = AiTask.AUTO,
    val instruction: String = "",
    val model: String = "",
    val offline: Boolean = false,
    val variant: AiVariant = AiVariant()
) {
    val title: String
        get() = variant.name.ifBlank { task.label } + if (instruction.isBlank()) "" else "·$instruction"
}

/** AI 请求描述（纯数据，便于 JVM 单测验证提示词分支） */
data class AiRequest(
    val task: AiTask,
    val instruction: String = "",
    val config: AiConfig = AiConfig(),
    /** 内置 LUT 清单文本（id｜说明） */
    val lutChoices: String = "",
    /** 当前参数的可读摘要（CRITIQUE / 增量指令用） */
    val currentSummary: String = "",
    /** 纯文本模式下的画面统计摘要（不传图时给模型推断场景用） */
    val statsSummary: String = ""
)
