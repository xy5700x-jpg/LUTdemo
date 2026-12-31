package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** 多个蒙版之间的组合方式：叠加 / 减去 / 相交 */
@Serializable
enum class MaskCombine(val label: String) {
    ADD("叠加"),
    SUBTRACT("减去"),
    INTERSECT("相交")
}

/** 范围选取类型：颜色范围 / 亮度范围 / 端侧分割结果 */
@Serializable
enum class RangeKind(val label: String) {
    COLOR("颜色范围"),
    LUMA("亮度范围"),
    SEGMENT("智能分割")
}

/** 端侧分割的语义类别 */
@Serializable
enum class SegmentClass(val label: String) {
    SKY("天空"),
    PERSON("人物"),
    BACKGROUND("背景"),
    FOREGROUND("主体")
}

/**
 * 范围蒙版：按像素颜色 / 亮度 / 分割结果生成权重，与几何蒙版共用同一套局部调整。
 *
 * 所有输入都是归一化值，权重 0..1，纯 Kotlin 可单测；
 * 分割灰度图由 [com.example.lutdemo.core.adjust.LocalMaskApplier] 在准备阶段加载。
 */
@Serializable
data class MaskRange(
    val kind: RangeKind = RangeKind.COLOR,
    /** 目标色相 0..360；容差为角度 */
    val hue: Float = 210f,
    val hueTolerance: Float = 40f,
    /** 低于该饱和度的像素不参与颜色选取 */
    val minSaturation: Float = 0.12f,
    /** 亮度范围 0..1（LUMA / COLOR 共用） */
    val lumaMin: Float = 0f,
    val lumaMax: Float = 1f,
    val segment: SegmentClass = SegmentClass.SKY,
    /** 分割掩码文件路径（应用私有目录，灰度 PNG） */
    val segmentPath: String = "",
    /** 边缘柔化 0..1 */
    val soften: Float = 0.35f
) {
    val isValid: Boolean
        get() = when (kind) {
            RangeKind.SEGMENT -> segmentPath.isNotBlank()
            RangeKind.LUMA -> lumaMax > lumaMin
            RangeKind.COLOR -> hueTolerance > 0f
        }
}

/** 范围权重的纯函数实现：输入 RGB（0..1）与可选的分割灰度（0..1） */
object RangeMath {

    fun weight(range: MaskRange, r: Float, g: Float, b: Float, segmentWeight: Float = 0f): Float {
        if (!range.isValid) return 0f
        val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
        val lumaOk = lum >= range.lumaMin && lum <= range.lumaMax
        val raw = when (range.kind) {
            RangeKind.SEGMENT -> segmentWeight
            RangeKind.LUMA -> if (lumaOk) 1f else 0f
            RangeKind.COLOR -> {
                if (!lumaOk) 0f else colorWeight(range, r, g, b)
            }
        }
        return raw.coerceIn(0f, 1f)
    }

    /** 组合累积权重与当前蒙版权重 */
    fun combine(accumulated: Float, current: Float, mode: MaskCombine): Float = when (mode) {
        MaskCombine.ADD -> (accumulated + current).coerceIn(0f, 1f)
        MaskCombine.SUBTRACT -> (accumulated - current).coerceIn(0f, 1f)
        MaskCombine.INTERSECT -> min(accumulated, current)
    }

    private fun colorWeight(range: MaskRange, r: Float, g: Float, b: Float): Float {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        if (delta < 1e-5f) return 0f
        val sat = delta / maxC.coerceAtLeast(1e-5f)
        if (sat < range.minSaturation) return 0f
        val hue = when {
            maxC == r -> ((g - b) / delta) % 6f
            maxC == g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        } * 60f
        val normalized = (hue + 360f) % 360f
        val target = (range.hue + 360f) % 360f
        var distance = abs(normalized - target)
        if (distance > 180f) distance = 360f - distance
        val tol = range.hueTolerance.coerceIn(1f, 180f)
        val soft = (range.soften * tol * 0.6f).coerceAtLeast(0.01f)
        return (1f - ((distance - tol) / soft).coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }
}
