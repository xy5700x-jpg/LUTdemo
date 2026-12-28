package com.example.lutdemo.ui

import android.graphics.Bitmap
import android.net.Uri
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.params.EditParams

/**
 * Demo 页面的完整 UI 状态。
 *
 * @param original  原图（预览尺寸，已按 EXIF 旋正）
 * @param processed 调色 + 水印后的预览图
 * @param params    当前全部编辑参数（同时也是预设序列化的内容）
 */
data class EditorUiState(
    val imageUri: Uri? = null,
    val original: Bitmap? = null,
    val processed: Bitmap? = null,
    val exif: ExifInfo? = null,
    val params: EditParams = EditParams(),
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    /** 一次性提示消息（Snackbar），消费后置空 */
    val message: String? = null
) {
    /** 当前 LUT 文件名，仅用于展示 */
    val lutName: String?
        get() = params.lutPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
}
