package com.example.lutdemo.ui

import android.graphics.Bitmap
import android.net.Uri
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.image.HistogramData
import com.example.lutdemo.core.params.EditParams

/** 一个内置风格的预览（缩略图已套好该风格） */
data class LutPreview(
    val id: String,
    val name: String,
    val path: String,
    val thumb: Bitmap?
)

/** 编辑器的工具分页（参考 Lightroom 移动端的底部工具条） */
enum class EditorTool(val label: String) {
    PRESETS("预设"),
    LIGHT("光效"),
    CURVE("曲线"),
    COLOR("颜色"),
    HSL("混色"),
    GRADING("分级"),
    EFFECTS("效果"),
    LUT("LUT"),
    WATERMARK("水印")
}

/**
 * Demo 页面的完整 UI 状态。
 *
 * @param original  原图（预览尺寸，已按 EXIF 旋正，并按当前旋转/翻转几何变换）
 * @param processed 调色 + 水印后的预览图
 * @param params    当前全部编辑参数（同时也是预设序列化的内容）
 * @param histogram 当前效果图的直方图（RGB + 亮度）
 * @param crashLog  上次崩溃堆栈（有值时弹窗展示，看过即清）
 */
data class EditorUiState(
    val imageUri: Uri? = null,
    val original: Bitmap? = null,
    val processed: Bitmap? = null,
    val exif: ExifInfo? = null,
    val params: EditParams = EditParams(),
    val lutPreviews: List<LutPreview> = emptyList(),
    val histogram: HistogramData? = null,
    val showHistogram: Boolean = true,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val eyedropperActive: Boolean = false,
    val batchRunning: Boolean = false,
    val batchTotal: Int = 0,
    val batchDone: Int = 0,
    val batchFailed: Int = 0,
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    val aiLoading: Boolean = false,
    val showAiKeyDialog: Boolean = false,
    val aiSummary: String? = null,
    val crashLog: String? = null,
    /** 一次性提示消息（Snackbar），消费后置空 */
    val message: String? = null
) {
    /** 当前 LUT 文件名，仅用于展示 */
    val lutName: String?
        get() = params.lutPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
}
