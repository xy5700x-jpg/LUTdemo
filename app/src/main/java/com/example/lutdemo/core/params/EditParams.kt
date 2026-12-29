package com.example.lutdemo.core.params

import com.example.lutdemo.core.watermark.WatermarkConfig
import kotlinx.serialization.Serializable

/**
 * 调色参数（可序列化，用于做预设）。
 *
 * 取值范围统一约定为 -100..100（中性值 0），暗角为 0..100（0 表示不处理）。
 */
@Serializable
data class Adjustments(
    /** 亮度 -100..100 */
    val brightness: Float = 0f,
    /** 对比度 -100..100 */
    val contrast: Float = 0f,
    /** 饱和度 -100..100，-100 为灰度 */
    val saturation: Float = 0f,
    /** 色温 -100(冷/蓝) .. 100(暖/黄) */
    val temperature: Float = 0f,
    /** 色调 -100(绿) .. 100(品红) */
    val tint: Float = 0f,
    /** 暗角 0..100 */
    val vignette: Float = 0f,
    /** 高光 -100..100：只作用于亮部，正向提亮、负向压暗 */
    val highlights: Float = 0f,
    /** 阴影 -100..100：只作用于暗部，正向提暗部、负向压暗 */
    val shadows: Float = 0f,
    /** 白色色阶 -100..100：只作用于最亮端 */
    val whites: Float = 0f,
    /** 黑色色阶 -100..100：只作用于最暗端 */
    val blacks: Float = 0f
) {
    /** 是否全部为中性值（可跳过整段计算） */
    val isNeutral: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f &&
            temperature == 0f && tint == 0f && vignette == 0f &&
            highlights == 0f && shadows == 0f && whites == 0f && blacks == 0f
}

/**
 * 一次编辑所需的全部参数，整体可序列化成 JSON 作为预设保存。
 *
 * @param lutPath     已经导入到应用私有目录的 .cube 文件绝对路径
 * @param lutStrength LUT 强度 0f..1f
 */
@Serializable
data class EditParams(
    val lutPath: String? = null,
    val lutStrength: Float = 1f,
    val adjustments: Adjustments = Adjustments(),
    val watermark: WatermarkConfig = WatermarkConfig()
)
