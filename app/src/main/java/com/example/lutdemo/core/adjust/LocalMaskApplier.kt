package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.LocalAdjustments
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskCombine
import com.example.lutdemo.core.params.RangeMath
import com.example.lutdemo.core.segment.SegmentStore
import kotlin.math.max
import kotlin.math.min

/**
 * 局部调整应用器：把每个蒙版的参数（曝光 / 对比度 / 色温 / 色调 / 饱和度 / 自然饱和度）
 * 按蒙版权重逐像素混合到图像上。
 *
 * 实现要点：
 * - 曝光 / 对比度 / 白平衡与全局管线同源，直接复用 [ToneLutBuilder]，保证观感一致；
 * - 饱和度 / 自然饱和度按权重线性插值，权重为 0 的像素完全不变；
 * - 纯 Kotlin 数组运算，天然支持大图分条带处理（只依赖全局坐标算权重）。
 */
object LocalMaskApplier {

    /** 预处理好的单个蒙版 */
    class PreparedMask internal constructor(
        val mask: LocalMask,
        internal val luts: ToneLutBuilder.ChannelLuts?,
        internal val saturation: Float,
        internal val vibrance: Float,
        internal val segment: SegmentStore.Grayscale? = null
    )

    class Prepared internal constructor(val masks: List<PreparedMask>)

    /** 过滤出真正生效的蒙版并预处理查找表；没有则返回 null */
    fun prepare(masks: List<LocalMask>): Prepared? {
        val list = masks.filter { usable(it) }.map { mask ->
            val adj = mask.adjustments
            val luts = if (adj.isToneNeutral) {
                null
            } else {
                ToneLutBuilder.build(
                    EditParams(
                        adjustments = Adjustments(
                            exposure = adj.exposure,
                            contrast = adj.contrast,
                            temperature = adj.temperature,
                            tint = adj.tint
                        )
                    )
                )
            }
            PreparedMask(
                mask = mask,
                luts = luts,
                saturation = adj.saturation.coerceIn(-100f, 100f),
                vibrance = adj.vibrance.coerceIn(-100f, 100f),
                segment = loadSegment(mask)
            )
        }
        return if (list.isEmpty()) null else Prepared(list)
    }

    /** 布尔修饰蒙版（减去 / 相交）不需要自带局部参数也要参与计算 */
    private fun usable(mask: LocalMask): Boolean =
        mask.enabled && mask.hasArea &&
            (!mask.adjustments.isNeutral || mask.combine != MaskCombine.ADD)

    private fun loadSegment(mask: LocalMask): SegmentStore.Grayscale? =
        mask.range?.takeIf { it.isValid }?.segmentPath?.let { SegmentStore.load(it) }

    /**
     * 对一段像素就地应用所有蒙版。
     *
     * @param yOffset    本段第一行的全局行号
     * @param fullHeight 整图高度
     */
    fun apply(
        pixels: IntArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        prepared: Prepared,
        count: Int = pixels.size
    ) {
        if (width <= 0 || rows <= 0 || fullHeight <= 0) return
        val total = count.coerceIn(0, min(pixels.size, width * rows))
        if (total <= 0) return
        val hasModifiers = prepared.masks.any { it.mask.combine != MaskCombine.ADD }
        val accumulated = if (hasModifiers) FloatArray(total) { 1f } else null

        for (pm in prepared.masks) {
            val hasTone = pm.luts != null
            val hasSat = pm.saturation != 0f || pm.vibrance != 0f
            if (!hasTone && !hasSat) continue
            val mask = pm.mask
            for (row in 0 until rows) {
                val rowStart = row * width
                if (rowStart >= total) break
                val y = yOffset + row
                for (x in 0 until width) {
                    val index = rowStart + x
                    if (index >= total) break
                    val own = MaskMath.weightWithColor(
                        mask, x, y, width, fullHeight, pixels[index],
                        SegmentStore.sample(pm.segment, x, y, width, fullHeight)
                    )
                    if (mask.combine != MaskCombine.ADD) {
                        if (accumulated != null) {
                            accumulated[index] = RangeMath.combine(accumulated[index], own, mask.combine)
                        }
                        continue
                    }
                    val w = own * (accumulated?.get(index) ?: 1f)
                    if (w <= 0.001f) continue
                    val color = pixels[index]
                    var r = ((color shr 16) and 0xFF).toFloat()
                    var g = ((color shr 8) and 0xFF).toFloat()
                    var b = (color and 0xFF).toFloat()

                    val luts = pm.luts
                    if (luts != null) {
                        val lr = luts.r[r.toInt().coerceIn(0, 255)].toFloat()
                        val lg = luts.g[g.toInt().coerceIn(0, 255)].toFloat()
                        val lb = luts.b[b.toInt().coerceIn(0, 255)].toFloat()
                        r += (lr - r) * w
                        g += (lg - g) * w
                        b += (lb - b) * w
                    }

                    if (hasSat) {
                        val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b)
                        var factor = 1f
                        if (pm.saturation != 0f) {
                            factor += (pm.saturation / 100f) * w
                        }
                        if (pm.vibrance != 0f) {
                            // 当前像素饱和度越低，自然饱和度影响越大
                            val currentSat = if (lum <= 0.001f) 0f else {
                                val maxC = max(r, max(g, b))
                                ((maxC - min(r, min(g, b))) / maxC).coerceIn(0f, 1f)
                            }
                            factor += (pm.vibrance / 100f) * w * (1f - currentSat) * 0.85f
                        }
                        if (factor != 1f) {
                            val f = factor.coerceAtLeast(0f)
                            r = lum + (r - lum) * f
                            g = lum + (g - lum) * f
                            b = lum + (b - lum) * f
                        }
                    }

                    val outR = r.coerceIn(0f, 255f).toInt()
                    val outG = g.coerceIn(0f, 255f).toInt()
                    val outB = b.coerceIn(0f, 255f).toInt()
                    pixels[index] = (color and 0xFF000000.toInt()) or
                        (outR shl 16) or (outG shl 8) or outB
                }
            }
        }
    }

    // ---------------------------------------------------------------- 浮点高精度版本

    /** 浮点版的单个蒙版（查表为 0..1 连续精度，避免逐级 8bit 舍入） */
    class FloatPreparedMask internal constructor(
        val mask: LocalMask,
        internal val tone: ToneLutBuilder.FloatChannelLuts?,
        internal val saturation: Float,
        internal val vibrance: Float,
        internal val segment: SegmentStore.Grayscale? = null
    )

    class FloatPrepared internal constructor(val masks: List<FloatPreparedMask>)

    /** 预处理浮点蒙版；没有生效蒙版时返回 null */
    fun prepareFloat(masks: List<LocalMask>): FloatPrepared? {
        val list = masks.filter { usable(it) }.map { mask ->
            val adj = mask.adjustments
            val tone = if (adj.isToneNeutral) {
                null
            } else {
                ToneLutBuilder.buildFloat(
                    EditParams(
                        adjustments = Adjustments(
                            exposure = adj.exposure,
                            contrast = adj.contrast,
                            temperature = adj.temperature,
                            tint = adj.tint
                        )
                    )
                )
            }
            FloatPreparedMask(
                mask = mask,
                tone = tone,
                saturation = adj.saturation.coerceIn(-100f, 100f),
                vibrance = adj.vibrance.coerceIn(-100f, 100f),
                segment = loadSegment(mask)
            )
        }
        return if (list.isEmpty()) null else FloatPrepared(list)
    }

    /**
     * 对一段浮点 RGB（0..1）就地应用所有蒙版，运算顺序与 [apply] 一致。
     */
    fun applyFloat(
        rs: FloatArray,
        gs: FloatArray,
        bs: FloatArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        prepared: FloatPrepared,
        count: Int = min(rs.size, width * rows)
    ) {
        if (width <= 0 || rows <= 0 || fullHeight <= 0) return
        val total = count.coerceIn(0, min(width * rows, min(rs.size, min(gs.size, bs.size))))
        if (total <= 0) return
        val hasModifiers = prepared.masks.any { it.mask.combine != MaskCombine.ADD }
        val accumulated = if (hasModifiers) FloatArray(total) { 1f } else null

        for (pm in prepared.masks) {
            val hasTone = pm.tone != null
            val hasSat = pm.saturation != 0f || pm.vibrance != 0f
            if (!hasTone && !hasSat) continue
            val mask = pm.mask
            for (row in 0 until rows) {
                val rowStart = row * width
                if (rowStart >= total) break
                val y = yOffset + row
                for (x in 0 until width) {
                    val index = rowStart + x
                    if (index >= total) break
                    val color = ((rs[index].coerceIn(0f, 1f) * 255f).toInt() shl 16) or
                        ((gs[index].coerceIn(0f, 1f) * 255f).toInt() shl 8) or
                        (bs[index].coerceIn(0f, 1f) * 255f).toInt()
                    val own = MaskMath.weightWithColor(
                        mask, x, y, width, fullHeight, color,
                        SegmentStore.sample(pm.segment, x, y, width, fullHeight)
                    )
                    if (mask.combine != MaskCombine.ADD) {
                        if (accumulated != null) {
                            accumulated[index] = RangeMath.combine(accumulated[index], own, mask.combine)
                        }
                        continue
                    }
                    val w = own * (accumulated?.get(index) ?: 1f)
                    if (w <= 0.001f) continue
                    var r = rs[index]
                    var g = gs[index]
                    var b = bs[index]

                    val tone = pm.tone
                    if (tone != null) {
                        val lr = ToneLutBuilder.sample(tone.r, r)
                        val lg = ToneLutBuilder.sample(tone.g, g)
                        val lb = ToneLutBuilder.sample(tone.b, b)
                        r += (lr - r) * w
                        g += (lg - g) * w
                        b += (lb - b) * w
                    }

                    if (hasSat) {
                        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                        var factor = 1f
                        if (pm.saturation != 0f) {
                            factor += (pm.saturation / 100f) * w
                        }
                        if (pm.vibrance != 0f) {
                            val maxC = max(r, max(g, b))
                            val currentSat = if (lum <= 0.001f) 0f else {
                                ((maxC - min(r, min(g, b))) / maxC).coerceIn(0f, 1f)
                            }
                            factor += (pm.vibrance / 100f) * w * (1f - currentSat) * 0.85f
                        }
                        if (factor != 1f) {
                            val f = factor.coerceAtLeast(0f)
                            r = lum + (r - lum) * f
                            g = lum + (g - lum) * f
                            b = lum + (b - lum) * f
                        }
                    }

                    rs[index] = r.coerceIn(0f, 1f)
                    gs[index] = g.coerceIn(0f, 1f)
                    bs[index] = b.coerceIn(0f, 1f)
                }
            }
        }
    }
}
