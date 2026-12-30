package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.EditParams
import kotlin.math.min

/**
 * 调色总管：把 [ToneLutBuilder] 的逐通道 LUT、[ColorOps] 的跨通道颜色运算、
 * [GrainEffect] 颗粒与暗角合成一条逐像素管线。
 *
 * 调用方式（大图按横条处理）：
 * ```
 * val prepared = ColorGrader.prepare(params)   // 参数变化时只算一次
 * if (prepared != null) {
 *     ColorGrader.apply(pixels, width, rows, prepared, yOffset = y, fullHeight = height, count = count)
 * }
 * ```
 *
 * 注意：3D LUT（.cube）在上游由 [com.example.lutdemo.core.lut.LutProcessor] 单独应用，
 * 本类只负责 LUT 之后的「基础调色 → 曲线 → 混色 → 分级 → 颗粒 → 暗角」。
 */
object ColorGrader {

    /**
     * 预处理好的参数快照：建表只做一次，逐条带复用。
     */
    class Prepared internal constructor(
        internal val luts: ToneLutBuilder.ChannelLuts?,
        internal val colorOps: ColorOps?,
        internal val grain: Float,
        internal val grainSize: Float,
        internal val vignette: Float
    )

    /**
     * 准备一次渲染所需的查表与运算对象；所有参数都是中性时返回 null（可跳过整段处理）。
     */
    fun prepare(params: EditParams): Prepared? {
        val adj = params.adjustments
        val luts = if (!adj.isToneNeutral || !params.toneCurve.isIdentity) {
            ToneLutBuilder.build(params)
        } else {
            null
        }
        val colorOps = ColorOps.from(adj, params.hsl, params.colorGrading)
        val grain = adj.grain.coerceIn(0f, 100f)
        val vignette = adj.vignette.coerceIn(0f, 100f)
        if (luts == null && colorOps == null && grain <= 0f && vignette <= 0f) return null
        return Prepared(
            luts = luts,
            colorOps = colorOps,
            grain = grain,
            grainSize = adj.grainSize.coerceIn(0f, 100f),
            vignette = vignette
        )
    }

    /**
     * 就地应用全部调色运算。
     *
     * @param pixels    ARGB_8888 像素数组
     * @param width     图像宽度
     * @param rows      本次处理的像素行数（大图分条时等于条高）
     * @param prepared  [prepare] 的结果
     * @param yOffset   本段第一行在整图中的行号（颗粒与暗角都按全局坐标计算）
     * @param fullHeight 整图高度
     * @param count     实际有效像素数（默认 pixels.size）
     */
    fun apply(
        pixels: IntArray,
        width: Int,
        rows: Int,
        prepared: Prepared,
        yOffset: Int = 0,
        fullHeight: Int = rows,
        count: Int = pixels.size
    ) {
        if (width <= 0 || rows <= 0) return
        val total = count.coerceIn(0, min(pixels.size, width * rows))
        if (total <= 0) return

        // 1) 逐通道色调映射（曝光 / 高光 / 阴影 / 白平衡 / 对比度 / 曲线）
        val luts = prepared.luts
        if (luts != null) {
            val rLut = luts.r
            val gLut = luts.g
            val bLut = luts.b
            for (i in 0 until total) {
                val color = pixels[i]
                val r = rLut[(color shr 16) and 0xFF]
                val g = gLut[(color shr 8) and 0xFF]
                val b = bLut[color and 0xFF]
                pixels[i] = (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }

        // 2) 跨通道颜色运算（自然饱和度 / 饱和度 / 混色 / 色彩分级）
        prepared.colorOps?.apply(pixels, total)

        // 3) 颗粒
        if (prepared.grain > 0f) {
            GrainEffect.apply(pixels, width, rows, yOffset, fullHeight, prepared.grain, prepared.grainSize)
        }

        // 4) 暗角
        if (prepared.vignette > 0f) {
            applyVignette(pixels, width, rows, yOffset, fullHeight, prepared.vignette, total)
        }
    }

    /** 暗角：按到画面中心的归一化距离平方压暗，逐行预计算避免每像素开方 */
    private fun applyVignette(
        pixels: IntArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        vignette: Float,
        total: Int
    ) {
        if (width <= 1 || fullHeight <= 1) return
        val amount = vignette.coerceIn(0f, 100f) / 100f * 0.9f
        val halfWidth = width / 2f
        val halfHeight = fullHeight / 2f
        val dx2 = FloatArray(width) { x ->
            val nx = (x + 0.5f - halfWidth) / halfWidth
            nx * nx
        }
        for (y in 0 until rows) {
            val rowStart = y * width
            if (rowStart >= total) break
            val ny = ((y + yOffset) + 0.5f - halfHeight) / halfHeight
            val dy2 = ny * ny
            for (x in 0 until width) {
                val index = rowStart + x
                if (index >= total) break
                val distance2 = (dx2[x] + dy2).coerceIn(0f, 1f)
                val factor = 1f - amount * distance2
                val color = pixels[index]
                val r = clampByte(((color shr 16) and 0xFF) * factor)
                val g = clampByte(((color shr 8) and 0xFF) * factor)
                val b = clampByte((color and 0xFF) * factor)
                pixels[index] = (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private fun clampByte(value: Float): Int = when {
        value <= 0f -> 0
        value >= 255f -> 255
        else -> (value + 0.5f).toInt()
    }
}
