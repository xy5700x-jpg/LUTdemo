package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable

/**
 * 单一影调范围的着色（色轮）：色相 0..360，饱和度 0..100。
 */
@Serializable
data class SplitTone(
    /** 色相 0..360（0 红、120 绿、240 蓝） */
    val hue: Float = 0f,
    /** 饱和度 0..100，0 表示不着色 */
    val saturation: Float = 0f
) {
    val isNeutral: Boolean get() = saturation <= 0f
}

/**
 * 色彩分级（分离色调）：分别给阴影 / 中间调 / 高光染色。
 *
 * @param balance -100..100：正值把权重推向高光，负值推向阴影
 */
@Serializable
data class ColorGrading(
    val shadows: SplitTone = SplitTone(),
    val midtones: SplitTone = SplitTone(),
    val highlights: SplitTone = SplitTone(),
    val balance: Float = 0f
) {
    val isNeutral: Boolean
        get() = shadows.isNeutral && midtones.isNeutral && highlights.isNeutral

    companion object {
        val NEUTRAL = ColorGrading()
    }
}
