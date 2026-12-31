package com.example.lutdemo.core.watermark

import kotlinx.serialization.Serializable

/** 水印内容来源 */
@Serializable
enum class WatermarkMode {
    /** 不画水印 */
    NONE,

    /** 固定文字 */
    CUSTOM,

    /** 由 EXIF 模板自动生成 */
    EXIF
}

/** 水印在画面中的位置 */
@Serializable
enum class WatermarkPosition {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER
}

/**
 * 水印配置（可序列化）。
 *
 * 尺寸、边距都用「短边百分比」而不是 px / sp，这样预览图（缩小过的）和
 * 导出原图（全尺寸）能画出视觉一致的水印。
 *
 * @param text            自定义文字（[WatermarkMode.CUSTOM] 时使用）
 * @param template        EXIF 模板（[WatermarkMode.EXIF] 时使用），占位符见 [ExifWatermarkFormatter]
 * @param fontSizePercent 字号，占图片短边的百分比
 * @param color           ARGB 颜色
 * @param alpha           不透明度 0f..1f
 * @param marginPercent   边距，占图片短边的百分比
 */
@Serializable
data class WatermarkConfig(
    val mode: WatermarkMode = WatermarkMode.NONE,
    val text: String = "",
    val template: String = ExifWatermarkFormatter.DEFAULT_TEMPLATE,
    val fontSizePercent: Float = 3.2f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val alpha: Float = 0.85f,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val marginPercent: Float = 3f,
    /** 图片水印（logo）在应用私有目录的绝对路径；null 表示没有 */
    val imagePath: String? = null,
    /** logo 宽度，占图片短边的百分比 1..60 */
    val imageScalePercent: Float = 14f,
    /** logo 不透明度 0f..1f */
    val imageOpacity: Float = 0.85f,
    /** logo 位置（与文字位置独立） */
    val imagePosition: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    /** logo 边距，占短边的百分比 */
    val imageMarginPercent: Float = 3f
) {
    /** 是否有图片水印 */
    val hasImage: Boolean get() = !imagePath.isNullOrBlank()
}
