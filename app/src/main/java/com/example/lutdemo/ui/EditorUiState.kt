package com.example.lutdemo.ui

import android.graphics.Bitmap
import android.net.Uri
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.analyze.PhotoScore
import com.example.lutdemo.core.params.EditParams

/** 一个内置风格的预览（缩略图已套好该风格） */
data class LutPreview(
    val id: String,
    val name: String,
    val path: String,
    val thumb: Bitmap?
)

/** 首页「最近编辑」条目（只存在内存里，重启后清空） */
data class RecentEdit(
    val uri: Uri,
    val name: String,
    val thumb: Bitmap?
)

/** AI 分析结果，用于结果卡片展示 */
data class AiResult(
    val scene: String,
    val summary: String,
    val lutName: String?,
    val tags: List<String>
)

/** 当前显示哪一屏 */
enum class EditorRoute { HOME, EDITOR }

/**
 * 页面的完整 UI 状态。
 *
 * @param original  原图（预览尺寸，已按 EXIF 旋正）
 * @param processed 调色 + 水印后的预览图
 * @param params    当前全部编辑参数（同时也是预设序列化的内容）
 * @param crashLog  上次崩溃堆栈（有值时弹窗展示，看过即清）
 */
data class EditorUiState(
    val route: EditorRoute = EditorRoute.HOME,
    val imageUri: Uri? = null,
    val imageName: String = "未命名",
    /** 原图像素宽（不是预览图宽） */
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val original: Bitmap? = null,
    val processed: Bitmap? = null,
    val exif: ExifInfo? = null,
    val params: EditParams = EditParams(),
    val lutPreviews: List<LutPreview> = emptyList(),
    /** 胶片条「原图」格用的未调色底图缩略图 */
    val originalThumb: Bitmap? = null,
    val recent: List<RecentEdit> = emptyList(),
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    val aiLoading: Boolean = false,
    val aiResult: AiResult? = null,
    /** 照片体检评分（传统算法分析，未出结果时为 null） */
    val photoScore: PhotoScore? = null,
    /** 体检 / 一键增强分析进行中 */
    val analyzing: Boolean = false,
    val showAiKeyDialog: Boolean = false,
    val crashLog: String? = null,
    /** 一次性提示消息（Snackbar），消费后置空 */
    val message: String? = null
) {
    val hasImage: Boolean
        get() = imageUri != null

    /** 顶栏副标题：3936 × 2624 · 24MP */
    val sizeText: String
        get() = if (imageWidth > 0 && imageHeight > 0) {
            val mp = imageWidth.toLong() * imageHeight / 1_000_000
            "$imageWidth × $imageHeight · ${mp}MP"
        } else {
            "原图分辨率"
        }
}
