package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable

/**
 * 镜头校正（手动）：畸变 / 暗角补偿 / 色散，全部 -100..100，0 为不处理。
 *
 * - distortion：正值校正桶形畸变（画面四角向外拉），负值校正枕形畸变（向内收）
 * - vignette：正值提亮四角（补偿镜头暗角），负值压暗四角
 * - chromatic：正值消除横向色差（红 / 蓝通道沿半径方向向内收）
 */
@Serializable
data class LensCorrection(
    val distortion: Float = 0f,
    val vignette: Float = 0f,
    val chromatic: Float = 0f
) {
    val isNeutral: Boolean
        get() = distortion == 0f && vignette == 0f && chromatic == 0f
}

/** 图层混合模式（双重曝光 / 纹理叠加用） */
@Serializable
enum class LayerMode(val label: String) {
    NORMAL("正常"),
    MULTIPLY("正片叠底"),
    SCREEN("滤色"),
    OVERLAY("叠加"),
    SOFT_LIGHT("柔光"),
    DARKEN("变暗"),
    LIGHTEN("变亮")
}

/**
 * 叠加图层：把一张外部图片（双重曝光素材 / 纸纹 / 漏光素材）按混合模式叠到当前画面上。
 *
 * @param imagePath 叠加图已复制到应用私有目录的绝对路径；null 表示未启用
 * @param opacity   不透明度 0..100
 */
@Serializable
data class OverlayConfig(
    val imagePath: String? = null,
    val mode: LayerMode = LayerMode.SOFT_LIGHT,
    val opacity: Float = 60f
) {
    val isActive: Boolean
        get() = !imagePath.isNullOrBlank() && opacity > 0f

    val isNeutral: Boolean
        get() = !isActive
}
