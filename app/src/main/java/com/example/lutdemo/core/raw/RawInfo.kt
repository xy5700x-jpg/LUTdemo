package com.example.lutdemo.core.raw

/**
 * 当前正在编辑的图片来自 RAW 文件时，给界面展示的摘要信息。
 *
 * @param kind          RAW 容器类型，如 DNG / ARW / CR2 / NEF / RAF
 * @param rawWidth      容器里记录的 RAW 画幅宽（DNG 取 DefaultCropSize，其它取 CFA IFD 的宽高；可能含边缘）
 * @param rawHeight     容器里记录的 RAW 画幅高
 * @param previewWidth  实际用于编辑的位图宽（已按方向旋正）
 * @param previewHeight 实际用于编辑的位图高
 * @param nativeDecode  是否走的原生解码（LibRaw / DNG 解拜耳；false 表示内嵌 JPEG 预览）
 * @param downscaled    原生解码时是否因内存不足退回半尺寸（导出结果提示用）
 * @param wbKelvin      由相机白平衡增益换算出的机内白平衡色温（近似值，单位 K）
 */
data class RawInfo(
    val kind: String,
    val rawWidth: Int? = null,
    val rawHeight: Int? = null,
    val previewWidth: Int = 0,
    val previewHeight: Int = 0,
    val nativeDecode: Boolean = false,
    val downscaled: Boolean = false,
    val wbKelvin: Int? = null
) {
    /** 内嵌预览长边太小（小于 1024px）时提醒用户；原生解码没有这个问题 */
    val lowResolution: Boolean
        get() = !nativeDecode && maxOf(previewWidth, previewHeight) in 1 until 1024

    /** 预览区下方展示的一行说明 */
    val summary: String
        get() = buildString {
            append("RAW · ").append(kind)
            if (nativeDecode) {
                append(" · 原生解码 ").append(previewWidth).append('×').append(previewHeight)
                if (wbKelvin != null && wbKelvin > 0) {
                    append(" · 机内白平衡 ≈ ").append(wbKelvin).append('K')
                }
                return@buildString
            }
            val hasRawSize = rawWidth != null && rawHeight != null && rawWidth > 0 && rawHeight > 0
            // RAW 画幅与预览尺寸完全相同时不重复展示（例如内嵌的就是全尺寸预览）
            val sameAsPreview = hasRawSize && rawWidth == previewWidth && rawHeight == previewHeight
            if (hasRawSize && !sameAsPreview) {
                append(" · 画幅 ").append(rawWidth).append('×').append(rawHeight)
            }
            append(" · 内嵌预览 ").append(previewWidth).append('×').append(previewHeight)
            if (lowResolution) append("（预览分辨率偏低）")
        }
}
