package com.example.lutdemo.ui

import android.graphics.Bitmap
import android.net.Uri
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.ai.AiBatchOptions
import com.example.lutdemo.core.ai.AiConfig
import com.example.lutdemo.core.ai.AiHistoryEntry
import com.example.lutdemo.core.ai.AiTask
import com.example.lutdemo.core.adjust.ScopeMode
import com.example.lutdemo.core.automation.EditRule
import com.example.lutdemo.core.edit.EditStep
import com.example.lutdemo.core.ai.AiVariant
import com.example.lutdemo.core.image.HistogramData
import com.example.lutdemo.core.lut.BuiltInLuts
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.RecentEdit
import com.example.lutdemo.core.params.Snapshot
import com.example.lutdemo.core.raw.RawInfo
import com.example.lutdemo.ui.theme.ThemeMode

/** 一个内置风格的预览（缩略图已套好该风格） */
data class LutPreview(
    val id: String,
    val name: String,
    val path: String,
    val thumb: Bitmap?,
    /** 分类：胶片 / 电影 / 日系 / 氛围 / 黑白 */
    val group: String = "",
    /** 一句话风格说明 */
    val subtitle: String = ""
)

/** 编辑器的工具分页（参考 Lightroom 移动端的底部工具条） */
enum class EditorTool(val label: String) {
    PRESETS("预设"),
    LIGHT("光效"),
    CURVE("曲线"),
    COLOR("颜色"),
    HSL("混色"),
    GRADING("分级"),
    LOCAL("局部"),
    DETAIL("细节"),
    EFFECTS("效果"),
    FILM("胶片"),
    FRAME("画框"),
    GEOMETRY("裁剪"),
    HEAL("修复"),
    LUT("LUT"),
    WATERMARK("水印"),
    AI("AI")
}

/**
 * Demo 页面的完整 UI 状态。
 *
 * @param original      原图（预览尺寸，已按 EXIF 旋正，并按当前裁剪 / 几何变换、修复处理）
 * @param sourcePreview 未经任何几何 / 裁剪 / 修复处理的原始预览（裁剪编辑器画框用）
 * @param processed     调色 + 水印 / 画框后的预览图
 * @param params        当前全部编辑参数（同时也是预设序列化的内容）
 * @param histogram     当前效果图的直方图（RGB + 亮度）
 * @param snapshots     命名快照列表
 */
data class EditorUiState(
    val imageUri: Uri? = null,
    val original: Bitmap? = null,
    val sourcePreview: Bitmap? = null,
    val processed: Bitmap? = null,
    val exif: ExifInfo? = null,
    /** 当前图片来自 RAW 时的容器类型与原生解码 / 内嵌预览信息；普通图片为 null */
    val rawInfo: RawInfo? = null,
    val params: EditParams = EditParams(),
    val lutPreviews: List<LutPreview> = emptyList(),
    /** 风格画廊第一格「原图」的缩略图 */
    val lutOriginalThumb: Bitmap? = null,
    val histogram: HistogramData? = null,
    val showHistogram: Boolean = true,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val eyedropperActive: Boolean = false,
    /** 局部蒙版：当前选中的蒙版 id 与「在画面上取点」状态 */
    val selectedMaskId: Long? = null,
    val maskTapActive: Boolean = false,
    /** 画笔新笔触半径（占短边比例） */
    val brushRadius: Float = 0.08f,
    /** 画笔硬度 0.1..1（内部满强度半径占比） */
    val brushHardness: Float = 0.55f,
    /** 画笔流量 0.05..1（新笔触强度） */
    val brushFlow: Float = 1f,
    /** 画笔是否处于擦除模式（落笔写进 eraseStamps） */
    val maskEraseMode: Boolean = false,
    /** 修复笔：模式开关与半径（短边百分比） */
    val healMode: Boolean = false,
    val healRadiusPercent: Float = 2.5f,
    val snapshots: List<Snapshot> = emptyList(),
    /** 已复制的调色参数（跨图片粘贴 / 沿用上一张） */
    val copiedParams: EditParams? = null,
    /** 当前正在调强度的配方名与强度（0..1） */
    val activeRecipeName: String? = null,
    val recipeStrength: Float = 1f,
    /** LUT 收藏与最近使用 */
    val favoriteLutIds: Set<String> = emptySet(),
    val recentLutIds: List<String> = emptyList(),
    /** 最近编辑记录 */
    val recentEdits: List<RecentEdit> = emptyList(),
    /** 启动时检测到上次未完成的草稿 */
    val draftAvailable: Boolean = false,
    val referenceBusy: Boolean = false,
    val batchRunning: Boolean = false,
    val batchTotal: Int = 0,
    val batchDone: Int = 0,
    val batchFailed: Int = 0,
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    /** 当前工具分页（提到 VM 里，便于「AI 修图」按钮直接跳转） */
    val activeTool: EditorTool = EditorTool.PRESETS,
    val aiLoading: Boolean = false,
    val showAiSettings: Boolean = false,
    val aiConfig: AiConfig = AiConfig(),
    val aiTask: AiTask = AiTask.AUTO,
    val aiInstruction: String = "",
    /** 本次分析得到的候选方案 */
    val aiVariants: List<AiVariant> = emptyList(),
    val aiCritique: String = "",
    val aiModel: String = "",
    val aiOffline: Boolean = false,
    /** 已应用方案的强度 0..1（0 = 回到套用前） */
    val aiStrength: Float = 1f,
    /** 是否已经应用过方案（决定强度滑杆是否可用） */
    val aiApplied: Boolean = false,
    val aiHistory: List<AiHistoryEntry> = emptyList(),
    val aiSummary: String? = null,
    /** 批量 AI 修图配置与进度 */
    val aiBatchOptions: AiBatchOptions = AiBatchOptions(),
    val aiBatchRunning: Boolean = false,
    val aiBatchTotal: Int = 0,
    val aiBatchDone: Int = 0,
    val aiBatchFailed: Int = 0,
    val aiBatchExported: Int = 0,
    val aiBatchOffline: Int = 0,
    val aiBatchCurrent: String = "",
    val aiBatchModel: String = "",
    /** 非破坏性编辑步骤链（可跳步、可导出工程） */
    val editSteps: List<EditStep> = emptyList(),
    val editCursor: Int = -1,
    /** 规则化自动化 */
    val rules: List<EditRule> = emptyList(),
    val rulesEnabled: Boolean = false,
    /** 专业监视工具 / GPU 与色彩管理选项 */
    val scopeMode: ScopeMode = ScopeMode.OFF,
    val gpuEnabled: Boolean = false,
    val wideGamut: Boolean = false,
    val softProof: Boolean = false,
    val copyright: String = "",
    val segmentStatus: String = "",
    val crashLog: String? = null,
    /** 主题模式（跟随系统 / 浅色 / 深色），本机持久化 */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 一次性提示消息（Snackbar），消费后置空 */
    val message: String? = null
) {
    /** 当前 LUT 名称：内置风格显示中文名，从文件导入的 LUT 显示文件名 */
    val lutName: String?
        get() = params.lutPath?.takeIf { it.isNotBlank() }?.let { path ->
            val fileName = path.substringAfterLast('/')
            BuiltInLuts.byFileName(fileName)?.name ?: fileName
        }

    /** 内置风格的一句话说明；导入的 LUT 为 null */
    val lutSubtitle: String?
        get() = params.lutPath?.let { path ->
            BuiltInLuts.byFileName(path.substringAfterLast('/'))?.subtitle
        }
}
