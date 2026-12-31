package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable

/**
 * 细节调整（空间滤波类），全部 0..100 或 -100..100，中性值为 0。
 *
 * - sharpen   锐化：USM 小半径反差增强 0..100
 * - clarity   清晰度：中大半径局部对比度 -100..100
 * - dehaze    去雾：暗通道近似，负值加雾 -100..100
 * - denoise   降噪：边缘保持的 3×3 平滑 0..100
 * - texture   纹理：高频细纹反差（与清晰度的中频局部对比分离） -100..100
 */
@Serializable
data class DetailAdjustments(
    val sharpen: Float = 0f,
    val clarity: Float = 0f,
    val dehaze: Float = 0f,
    val denoise: Float = 0f,
    val texture: Float = 0f
) {
    val isNeutral: Boolean
        get() = sharpen == 0f && clarity == 0f && dehaze == 0f && denoise == 0f && texture == 0f
}

/**
 * 胶片氛围效果（0..100）。
 *
 * - glow       辉光：高光提取后模糊叠加（screen），模拟柔光镜 / 胶片高光溢出
 * - lightLeak  漏光：从右上角斜向渗入的暖色光斑，screen 混合
 * - softFocus  柔焦：整体与模糊版本混合
 * - chroma     色差/紫边：RGB 通道沿半径方向径向偏移
 */
@Serializable
data class FilmEffects(
    val glow: Float = 0f,
    val lightLeak: Float = 0f,
    val softFocus: Float = 0f,
    val chroma: Float = 0f
) {
    val isNeutral: Boolean
        get() = glow == 0f && lightLeak == 0f && softFocus == 0f && chroma == 0f
}

/** 画框 / 留白配置 */
@Serializable
data class FrameConfig(
    /** 是否启用留白画框 */
    val enabled: Boolean = false,
    /** 四周边框宽度，占图片短边的百分比 0..20 */
    val borderPercent: Float = 4f,
    /** 底部额外留白（用于参数文字），占短边百分比 0..20 */
    val captionPercent: Float = 8f,
    /** 画框颜色 ARGB */
    val color: Int = 0xFFFFFFFF.toInt(),
    /** 是否在底部留白写 EXIF 参数 */
    val caption: Boolean = true,
    /** 参数文字模板（占位符同水印） */
    val captionTemplate: String = "{model} | {aperture} {shutter} {iso}",
    /** 参数文字颜色 ARGB */
    val captionColor: Int = 0xFF333333.toInt(),
    /** 参数文字字号，占短边百分比 */
    val captionSizePercent: Float = 2.2f
)

/** 局部调整可用的参数集合（-100..100，中性值 0；模糊 / 马赛克 0..100，0 表示不处理） */
@Serializable
data class LocalAdjustments(
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    /** 局部模糊 0..100（移轴 / 背景虚化 / 隐私打码） */
    val blur: Float = 0f,
    /** 局部马赛克 0..100（强度即马赛克块大小） */
    val mosaic: Float = 0f
) {
    val isNeutral: Boolean
        get() = exposure == 0f && contrast == 0f && temperature == 0f &&
            tint == 0f && saturation == 0f && vibrance == 0f &&
            blur == 0f && mosaic == 0f

    /** 是否只有空间类效果（模糊 / 马赛克），没有调色参数 */
    val hasSpatialOnly: Boolean
        get() = isToneNeutral && saturation == 0f && vibrance == 0f &&
            (blur != 0f || mosaic != 0f)

    /** 只影响逐通道色调映射的部分是否中性（可跳过建表） */
    val isToneNeutral: Boolean
        get() = exposure == 0f && contrast == 0f && temperature == 0f && tint == 0f
}

/** 局部蒙版类型 */
@Serializable
enum class MaskType(val label: String) {
    /** 线性渐变：按方向从一侧平滑过渡到另一侧 */
    LINEAR("线性渐变"),

    /** 径向（椭圆）：中心生效、向外羽化；可反向 */
    RADIAL("径向"),

    /** 画笔：一串圆形笔触叠加（坐标 / 半径归一化，可序列化） */
    BRUSH("画笔")
}

/**
 * 画笔的一个笔触：中心归一化坐标 (u,v)，半径占短边比例，强度 0..1。
 * 羽化固定由算法内侧平滑衰减，笔触之间取最大值合成。
 */
@Serializable
data class BrushStamp(
    val u: Float = 0.5f,
    val v: Float = 0.5f,
    val radius: Float = 0.08f,
    val strength: Float = 1f,
    /** 硬度 0.1..1：内部满强度半径占比，越大边缘越硬 */
    val hardness: Float = 0.55f
)

/**
 * 一个局部蒙版：作用区域（渐变 / 径向 / 画笔）+ 该区域内生效的调整量。
 *
 * 坐标全部归一化到 0..1（相对整张图），与分辨率无关，预览与导出完全一致。
 */
@Serializable
data class LocalMask(
    val id: Long = 0L,
    val type: MaskType = MaskType.LINEAR,
    val name: String = "",
    val enabled: Boolean = true,
    /** 线性渐变：方向角度（0° 表示从左到右，顺时针） */
    val angle: Float = 0f,
    /** 线性渐变：过渡带中心在画面上的位置 0..1 */
    val position: Float = 0.5f,
    /** 羽化宽度 0f..1f（0 为硬边，1 为整幅过渡） */
    val feather: Float = 0.5f,
    /** 径向 / 画笔取点中心 */
    val centerU: Float = 0.5f,
    val centerV: Float = 0.5f,
    /** 径向椭圆半径（相对宽 / 高的比例） */
    val radiusU: Float = 0.35f,
    val radiusV: Float = 0.35f,
    /** 径向是否反向（中心不生效、外面生效） */
    val invert: Boolean = false,
    /** 画笔笔触列表 */
    val stamps: List<BrushStamp> = emptyList(),
    /** 画笔擦除笔触（从画好的区域里减去） */
    val eraseStamps: List<BrushStamp> = emptyList(),
    /** 蒙版密度 0f..1f：整体权重缩放（1 为满效） */
    val density: Float = 1f,
    /** 与前面蒙版的布尔组合方式（默认叠加，保持旧行为） */
    val combine: MaskCombine = MaskCombine.ADD,
    /** 非空时改为按颜色 / 亮度 / 端侧分割结果选取区域，几何参数不参与 */
    val range: MaskRange? = null,
    val adjustments: LocalAdjustments = LocalAdjustments()
) {
    /** 区域是否足以产生效果（画笔至少要有一个笔触） */
    val hasArea: Boolean
        get() = type != MaskType.BRUSH || stamps.isNotEmpty()

    /** 是否包含空间类效果（模糊 / 马赛克） */
    val hasSpatialEffect: Boolean
        get() = enabled && hasArea && (adjustments.blur > 0f || adjustments.mosaic > 0f)

    /** 是否真的会改变画面：启用、有区域、且参数非中性 */
    val isEffective: Boolean
        get() = enabled && hasArea && !adjustments.isNeutral
}

/** 修复 / 消除笔的一个点：目标位置 + 取样位置（都用整图归一化坐标） */
@Serializable
data class HealSpot(
    val u: Float = 0.5f,
    val v: Float = 0.5f,
    /** 取样源位置（归一化） */
    val sourceU: Float = 0.5f,
    val sourceV: Float = 0.5f,
    /** 修复半径，占短边百分比 0.5..15 */
    val radiusPercent: Float = 2.5f,
    /** 羽化 0f..1f */
    val feather: Float = 0.5f,
    /** 混合强度 0f..1f */
    val strength: Float = 1f
)
