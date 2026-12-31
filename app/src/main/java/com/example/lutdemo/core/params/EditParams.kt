package com.example.lutdemo.core.params

import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import kotlinx.serialization.Serializable

/**
 * 基础调色参数（可序列化，用于预设 / 配方）。
 *
 * 取值范围统一约定为 -100..100（中性值 0）；
 * 暗角、颗粒强度、颗粒大小为 0..100（0 表示不处理）。
 *
 * 处理顺序见 [com.example.lutdemo.core.adjust.ColorGrader]：
 * 白平衡 → 曝光 → 高光/阴影/白色/黑色 → 对比度 → 亮度 → 曲线 → 色相/饱和度/混色/分级 → 颗粒 → 暗角。
 *
 * 旧版只有 brightness/contrast/saturation/temperature/tint/vignette，
 * 新增字段都带默认值，因此旧预设 JSON 仍可正常读取。
 */
@Serializable
data class Adjustments(
    /** 亮度 -100..100（加性偏移，兼容旧版） */
    val brightness: Float = 0f,
    /** 曝光 -100..100，映射到 ±2 EV（乘法增益） */
    val exposure: Float = 0f,
    /** 对比度 -100..100 */
    val contrast: Float = 0f,
    /** 高光 -100..100：负值压暗高光、正值提亮高光 */
    val highlights: Float = 0f,
    /** 阴影 -100..100：正值提亮暗部、负值压暗暗部 */
    val shadows: Float = 0f,
    /** 白色色阶 -100..100：主要作用在接近纯白的区域 */
    val whites: Float = 0f,
    /** 黑色色阶 -100..100：主要作用在接近纯黑的区域 */
    val blacks: Float = 0f,
    /** 色温 -100(冷/蓝) .. 100(暖/黄) */
    val temperature: Float = 0f,
    /** 色调 -100(绿) .. 100(品红) */
    val tint: Float = 0f,
    /** 自然饱和度 -100..100：优先提升低饱和像素，保护已经鲜艳的区域 */
    val vibrance: Float = 0f,
    /** 饱和度 -100..100，-100 为灰度 */
    val saturation: Float = 0f,
    /** 暗角 0..100 */
    val vignette: Float = 0f,
    /** 胶片颗粒强度 0..100 */
    val grain: Float = 0f,
    /** 胶片颗粒大小 0..100（相对画面短边，预览与导出口径一致） */
    val grainSize: Float = 35f
) {
    /** 是否全部为中性值（可跳过整段计算；grainSize 单独存在不生效） */
    val isNeutral: Boolean
        get() = brightness == 0f && exposure == 0f && contrast == 0f &&
            highlights == 0f && shadows == 0f && whites == 0f && blacks == 0f &&
            temperature == 0f && tint == 0f && vibrance == 0f && saturation == 0f &&
            vignette == 0f && grain == 0f

    /** 只影响「逐通道色调映射」的参数是否全部为中性（可跳过 LUT 建表阶段） */
    val isToneNeutral: Boolean
        get() = brightness == 0f && exposure == 0f && contrast == 0f &&
            highlights == 0f && shadows == 0f && whites == 0f && blacks == 0f &&
            temperature == 0f && tint == 0f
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
    val toneCurve: ToneCurve = ToneCurve(),
    val hsl: HslAdjustments = HslAdjustments(),
    val colorGrading: ColorGrading = ColorGrading(),
    val geometry: Geometry = Geometry(),
    val watermark: WatermarkConfig = WatermarkConfig(),
    /** 细节：锐化 / 清晰度 / 去雾 / 降噪 */
    val detail: DetailAdjustments = DetailAdjustments(),
    /** 胶片氛围：辉光 / 漏光 / 柔焦 / 色差 */
    val film: FilmEffects = FilmEffects(),
    /** 留白画框 + EXIF 参数文字 */
    val frame: FrameConfig = FrameConfig(),
    /** 局部蒙版（线性渐变 / 径向 / 画笔） */
    val localMasks: List<LocalMask> = emptyList(),
    /** 修复笔（克隆修复点，坐标基于源图） */
    val healSpots: List<HealSpot> = emptyList(),
    /** 镜头校正：畸变 / 暗角补偿 / 色散 */
    val lens: LensCorrection = LensCorrection(),
    /** 双重曝光 / 纹理叠加 */
    val overlay: OverlayConfig = OverlayConfig()
) {
    /** 除水印 / 几何 / 修复外，是否没有任何画面调整（LUT 也不算） */
    val hasNoColorEdits: Boolean
        get() = lutPath == null && adjustments.isNeutral &&
            toneCurve.isIdentity && hsl.isNeutral && colorGrading.isNeutral &&
            detail.isNeutral && film.isNeutral &&
            localMasks.none { it.isEffective } &&
            overlay.isNeutral

    /**
     * 完全没有任何视觉改动（不含水印 / 几何 / 修复也都没有）：
     * 用于导出时的「原图无损直出」——直接复制原始文件字节，不重新编码。
     */
    val isIdentity: Boolean
        get() = (lutPath == null || lutStrength <= 0f) &&
            adjustments.isNeutral && toneCurve.isIdentity && hsl.isNeutral &&
            colorGrading.isNeutral && detail.isNeutral && film.isNeutral &&
            geometry.isIdentity && frame.enabled.not() &&
            (watermark.mode == WatermarkMode.NONE ||
                (watermark.mode == WatermarkMode.CUSTOM && watermark.text.isBlank())) &&
            !watermark.hasImage &&
            localMasks.none { it.isEffective } &&
            healSpots.isEmpty() &&
            lens.isNeutral && overlay.isNeutral
}
