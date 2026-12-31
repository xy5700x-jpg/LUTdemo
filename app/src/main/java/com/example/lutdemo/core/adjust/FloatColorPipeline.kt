package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.lut.CubeLut
import com.example.lutdemo.core.params.EditParams
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 高精度浮点调色管线：把 3D LUT → 色调映射 → 混色/分级 → 漏光 → 颗粒 → 暗角 → 局部蒙版
 * 全部在 0..1 浮点空间里一次算完，最后只做 **一次** 8bit 量化。
 *
 * 相比逐级 8bit 整数管线（每一级都四舍五入到字节），这种做法的好处：
 * - 中间计算保留完整精度，不会逐级累积舍入误差；
 * - 低对比度渐变（天空、皮肤、暗部）不会被多级量化切成色带；
 * - 最终量化前叠加 8×8 有序抖动（Bayer），进一步打散残余的量化台阶；
 * - 完全没有调整时 [prepare] 返回 null，像素原样不动，不引入任何噪声。
 *
 * 大图仍然按条带调用 [applyBand]，查表在 [prepare] 阶段只构建一次。
 */
object FloatColorPipeline {

    /** 8×8 Bayer 有序抖动矩阵（0..63），相对 1 LSB 的偏移为 value/64 - 0.5 */
    private val BAYER8 = intArrayOf(
        0, 32, 8, 40, 2, 34, 10, 42,
        48, 16, 56, 24, 50, 18, 58, 26,
        12, 44, 4, 36, 14, 46, 6, 38,
        60, 28, 52, 20, 62, 30, 54, 22,
        3, 35, 11, 43, 1, 33, 9, 41,
        51, 19, 59, 27, 49, 17, 57, 25,
        15, 47, 7, 39, 13, 45, 5, 37,
        63, 31, 55, 23, 61, 29, 53, 21
    )

    /** 预处理好的全流程参数（查表只建一次，逐条带复用） */
    class Prepared internal constructor(
        internal val lut: CubeLut?,
        internal val lutStrength: Float,
        internal val tone: ToneLutBuilder.FloatChannelLuts?,
        internal val colorOps: ColorOps?,
        internal val grain: Float,
        internal val grainSize: Float,
        internal val vignette: Float,
        internal val leak: Float,
        internal val masks: LocalMaskApplier.FloatPrepared?
    ) {
        val isActive: Boolean
            get() = lut != null || tone != null || colorOps != null ||
                grain > 0f || vignette > 0f || leak > 0f || masks != null
    }

    /**
     * 构建一次渲染所需的浮点表；所有参数都是中性时返回 null（调用方跳过整段处理）。
     *
     * @param lut 已解析的 3D LUT；null 或强度为 0 时不使用
     */
    fun prepare(params: EditParams, lut: CubeLut?): Prepared? {
        val useLut = lut != null && params.lutStrength > 0f
        val adj = params.adjustments
        val tone = if (!adj.isToneNeutral || !params.toneCurve.isIdentity) {
            ToneLutBuilder.buildFloat(params)
        } else {
            null
        }
        val colorOps = ColorOps.from(adj, params.hsl, params.colorGrading)
        val grain = adj.grain.coerceIn(0f, 100f)
        val vignette = adj.vignette.coerceIn(0f, 100f)
        val leak = params.film.lightLeak.coerceIn(0f, 100f)
        val masks = LocalMaskApplier.prepareFloat(params.localMasks)
        if (!useLut && tone == null && colorOps == null &&
            grain <= 0f && vignette <= 0f && leak <= 0f && masks == null
        ) return null
        return Prepared(
            lut = if (useLut) lut else null,
            lutStrength = params.lutStrength.coerceIn(0f, 1f),
            tone = tone,
            colorOps = colorOps,
            grain = grain,
            grainSize = adj.grainSize.coerceIn(0f, 100f),
            vignette = vignette,
            leak = leak,
            masks = masks
        )
    }

    /**
     * 就地处理一段像素（ARGB_8888 数组）。
     *
     * @param yOffset 本段第一行在整图中的行号（漏光 / 颗粒 / 暗角 / 抖动都按全局坐标）
     */
    fun applyBand(
        pixels: IntArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        prepared: Prepared,
        count: Int = pixels.size
    ) {
        if (width <= 0 || rows <= 0) return
        val total = count.coerceIn(0, minOf(pixels.size, width * rows))
        if (total <= 0) return

        val rs = FloatArray(total)
        val gs = FloatArray(total)
        val bs = FloatArray(total)
        for (i in 0 until total) {
            val color = pixels[i]
            rs[i] = ((color shr 16) and 0xFF) / 255f
            gs[i] = ((color shr 8) and 0xFF) / 255f
            bs[i] = (color and 0xFF) / 255f
        }

        runFloat(rs, gs, bs, width, rows, yOffset, fullHeight, prepared, total)

        // 8) 单次 8bit 量化 + Bayer 抖动
        for (i in 0 until total) {
            val localY = i / width
            val x = i - localY * width
            val gy = (yOffset + localY) and 7
            val dither = BAYER8[(gy shl 3) or (x and 7)] / 64f - 0.5f
            val alpha = pixels[i] and 0xFF000000.toInt()
            val r = quantize(rs[i], dither)
            val g = quantize(gs[i], dither)
            val b = quantize(bs[i], dither)
            pixels[i] = alpha or (r shl 16) or (g shl 8) or b
        }
    }

    /**
     * 浮点管线主体：LUT → 色调映射 → 跨通道颜色运算 → 漏光 → 颗粒 → 暗角 → 局部蒙版。
     * 输入输出都是 0..1 浮点；[applyBand] 之后量化到 8bit，[applyBand16] 量化到 16bit。
     */
    private fun runFloat(
        rs: FloatArray,
        gs: FloatArray,
        bs: FloatArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        prepared: Prepared,
        total: Int
    ) {
        // 1) 3D LUT（三线性插值 + 强度混合，浮点域）
        val lut = prepared.lut
        if (lut != null) {
            applyLut(rs, gs, bs, lut, prepared.lutStrength, total)
        }

        // 2) 逐通道色调映射（白平衡/曝光/影调/对比度/曲线，高精度表插值）
        val tone = prepared.tone
        if (tone != null) {
            for (i in 0 until total) {
                rs[i] = ToneLutBuilder.sample(tone.r, rs[i])
                gs[i] = ToneLutBuilder.sample(tone.g, gs[i])
                bs[i] = ToneLutBuilder.sample(tone.b, bs[i])
            }
        }

        // 3) 跨通道颜色运算（自然饱和度 / 饱和度 / 混色 / 色彩分级）
        prepared.colorOps?.applyFloat(rs, gs, bs, total)
        clamp01(rs, gs, bs, total)

        // 4) 漏光
        if (prepared.leak > 0f) {
            applyLeak(rs, gs, bs, width, rows, yOffset, fullHeight, prepared.leak, total)
            clamp01(rs, gs, bs, total)
        }

        // 5) 颗粒
        if (prepared.grain > 0f) {
            applyGrain(rs, gs, bs, width, rows, yOffset, fullHeight, prepared.grain, prepared.grainSize, total)
            clamp01(rs, gs, bs, total)
        }

        // 6) 暗角
        if (prepared.vignette > 0f) {
            applyVignette(rs, gs, bs, width, rows, yOffset, fullHeight, prepared.vignette, total)
            clamp01(rs, gs, bs, total)
        }

        // 7) 局部蒙版
        prepared.masks?.let { masks ->
            LocalMaskApplier.applyFloat(
                rs = rs, gs = gs, bs = bs, width = width, rows = rows,
                yOffset = yOffset, fullHeight = fullHeight, prepared = masks, count = total
            )
        }
    }

    /**
     * 16bit 输出路径：与 [applyBand] 完全相同的浮点管线，但最后量化到 0..65535（不做 8bit 舍入）。
     * 用于 16bit TIFF 导出——调色全程浮点，只在最后一步写 16bit，不再经过 8bit 位图。
     */
    fun applyBand16(
        pixels: IntArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        prepared: Prepared?,
        outR: ShortArray,
        outG: ShortArray,
        outB: ShortArray,
        count: Int = pixels.size
    ) {
        if (width <= 0 || rows <= 0) return
        val total = count.coerceIn(0, minOf(pixels.size, width * rows, outR.size, outG.size, outB.size))
        if (total <= 0) return

        val rs = FloatArray(total)
        val gs = FloatArray(total)
        val bs = FloatArray(total)
        for (i in 0 until total) {
            val color = pixels[i]
            rs[i] = ((color shr 16) and 0xFF) / 255f
            gs[i] = ((color shr 8) and 0xFF) / 255f
            bs[i] = (color and 0xFF) / 255f
        }
        if (prepared != null) {
            runFloat(rs, gs, bs, width, rows, yOffset, fullHeight, prepared, total)
        }
        for (i in 0 until total) {
            outR[i] = quantize16(rs[i])
            outG[i] = quantize16(gs[i])
            outB[i] = quantize16(bs[i])
        }
    }

    private fun quantize16(value: Float): Short {
        val v = (value * 65535f + 0.5f).toInt()
        return (if (v < 0) 0 else if (v > 65535) 65535 else v).toShort()
    }

    /**
     * 只映射单个颜色（LUT + 色调映射 + 跨通道颜色运算，跳过空间类效果）。
     * 用于把当前调色配方导出成 3D LUT（.cube）：空间效果（颗粒 / 漏光 / 暗角 / 蒙版）
     * 本来就无法用 3D LUT 表示，导出时由调用方把这些参数置为中性。
     */
    fun mapColor(prepared: Prepared, r: Float, g: Float, b: Float): FloatArray {
        val rs = floatArrayOf(r.coerceIn(0f, 1f))
        val gs = floatArrayOf(g.coerceIn(0f, 1f))
        val bs = floatArrayOf(b.coerceIn(0f, 1f))
        val lut = prepared.lut
        if (lut != null) applyLut(rs, gs, bs, lut, prepared.lutStrength, 1)
        val tone = prepared.tone
        if (tone != null) {
            rs[0] = ToneLutBuilder.sample(tone.r, rs[0])
            gs[0] = ToneLutBuilder.sample(tone.g, gs[0])
            bs[0] = ToneLutBuilder.sample(tone.b, bs[0])
        }
        prepared.colorOps?.applyFloat(rs, gs, bs, 1)
        return floatArrayOf(
            rs[0].coerceIn(0f, 1f),
            gs[0].coerceIn(0f, 1f),
            bs[0].coerceIn(0f, 1f)
        )
    }

    private fun quantize(value: Float, dither: Float): Int {
        val v = value * 255f + dither + 0.5f
        return when {
            v <= 0f -> 0
            v >= 255f -> 255
            else -> v.toInt()
        }
    }

    private fun clamp01(rs: FloatArray, gs: FloatArray, bs: FloatArray, count: Int) {
        for (i in 0 until count) {
            val r = rs[i]
            val g = gs[i]
            val b = bs[i]
            rs[i] = if (r < 0f) 0f else if (r > 1f) 1f else r
            gs[i] = if (g < 0f) 0f else if (g > 1f) 1f else g
            bs[i] = if (b < 0f) 0f else if (b > 1f) 1f else b
        }
    }

    /** 浮点三线性 LUT 映射（输入输出都是 0..1） */
    private fun applyLut(
        rs: FloatArray,
        gs: FloatArray,
        bs: FloatArray,
        lut: CubeLut,
        strength: Float,
        count: Int
    ) {
        val amount = strength.coerceIn(0f, 1f)
        if (amount <= 0f) return
        val n = lut.size
        val data = lut.data
        val bStep = n * n * 3
        val gStep = n * 3
        val rStep = 3
        val last = (n - 1).toFloat()
        val inverse = 1f - amount
        val minR = lut.domainMin[0]; val rangeR = (lut.domainMax[0] - minR).let { if (it > 1e-6f) it else 1f }
        val minG = lut.domainMin[1]; val rangeG = (lut.domainMax[1] - minG).let { if (it > 1e-6f) it else 1f }
        val minB = lut.domainMin[2]; val rangeB = (lut.domainMax[2] - minB).let { if (it > 1e-6f) it else 1f }

        for (i in 0 until count) {
            val srcR = rs[i]
            val srcG = gs[i]
            val srcB = bs[i]

            val pr = (((srcR - minR) / rangeR).coerceIn(0f, 1f)) * last
            val pg = (((srcG - minG) / rangeG).coerceIn(0f, 1f)) * last
            val pb = (((srcB - minB) / rangeB).coerceIn(0f, 1f)) * last
            val r0 = pr.toInt().coerceAtMost(n - 2)
            val g0 = pg.toInt().coerceAtMost(n - 2)
            val b0 = pb.toInt().coerceAtMost(n - 2)
            val fr = pr - r0
            val fg = pg - g0
            val fb = pb - b0

            val base = b0 * bStep + g0 * gStep + r0 * rStep
            val c000 = base
            val c100 = base + rStep
            val c010 = base + gStep
            val c110 = base + gStep + rStep
            val c001 = base + bStep
            val c101 = base + bStep + rStep
            val c011 = base + bStep + gStep
            val c111 = base + bStep + gStep + rStep

            val outR = trilinear(data, c000, c100, c010, c110, c001, c101, c011, c111, fr, fg, fb, 0)
            val outG = trilinear(data, c000, c100, c010, c110, c001, c101, c011, c111, fr, fg, fb, 1)
            val outB = trilinear(data, c000, c100, c010, c110, c001, c101, c011, c111, fr, fg, fb, 2)

            rs[i] = (srcR * inverse + outR * amount).coerceIn(0f, 1f)
            gs[i] = (srcG * inverse + outG * amount).coerceIn(0f, 1f)
            bs[i] = (srcB * inverse + outB * amount).coerceIn(0f, 1f)
        }
    }

    private fun trilinear(
        data: FloatArray,
        c000: Int, c100: Int, c010: Int, c110: Int,
        c001: Int, c101: Int, c011: Int, c111: Int,
        fr: Float, fg: Float, fb: Float,
        channel: Int
    ): Float {
        val v000 = data[c000 + channel]
        val v100 = data[c100 + channel]
        val v010 = data[c010 + channel]
        val v110 = data[c110 + channel]
        val v001 = data[c001 + channel]
        val v101 = data[c101 + channel]
        val v011 = data[c011 + channel]
        val v111 = data[c111 + channel]
        val x00 = v000 + (v100 - v000) * fr
        val x10 = v010 + (v110 - v010) * fr
        val x01 = v001 + (v101 - v001) * fr
        val x11 = v011 + (v111 - v011) * fr
        val y0 = x00 + (x10 - x00) * fg
        val y1 = x01 + (x11 - x01) * fg
        return y0 + (y1 - y0) * fb
    }

    /** 漏光：右上角暖色光斑，screen 混合（公式与 ColorGrader 保持一致） */
    private fun applyLeak(
        rs: FloatArray,
        gs: FloatArray,
        bs: FloatArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        leak: Float,
        total: Int
    ) {
        if (width <= 1 || fullHeight <= 1) return
        val amount = leak.coerceIn(0f, 100f) / 100f
        val diagonal = sqrt((width * width + fullHeight * fullHeight).toFloat())
        val dx2 = FloatArray(width) { x ->
            val dx = (width - x).toFloat()
            dx * dx
        }
        for (y in 0 until rows) {
            val rowStart = y * width
            if (rowStart >= total) break
            val dy = (yOffset + y + 0.5f).toFloat()
            val dy2 = dy * dy
            for (x in 0 until width) {
                val index = rowStart + x
                if (index >= total) break
                val dist = sqrt(dx2[x] + dy2) / diagonal
                val t = ((0.95f - dist) / 0.8f).coerceIn(0f, 1f)
                val weight = t * t * amount
                if (weight <= 0.001f) continue
                val k = weight
                rs[index] = 1f - (1f - rs[index]) * (1f - 0.85f * k)
                gs[index] = 1f - (1f - gs[index]) * (1f - 0.56f * k)
                bs[index] = 1f - (1f - bs[index]) * (1f - 0.32f * k)
            }
        }
    }

    private fun applyGrain(
        rs: FloatArray,
        gs: FloatArray,
        bs: FloatArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        grain: Float,
        grainSize: Float,
        total: Int
    ) {
        val strength = (grain / 100f).coerceIn(0f, 1f)
        if (strength <= 0f) return
        val shortSide = minOf(width, fullHeight).coerceAtLeast(1)
        val cell = maxOf(1, (shortSide * (grainSize.coerceIn(0f, 100f) / 100f) * 0.004f).roundToInt())
        val amplitude = strength * 0.11f
        for (y in 0 until rows) {
            val rowStart = y * width
            if (rowStart >= total) break
            val cellY = (yOffset + y) / cell
            for (x in 0 until width) {
                val index = rowStart + x
                if (index >= total) break
                val noise = GrainEffect.noise(x / cell, cellY)
                if (noise == 0f) continue
                val delta = noise * amplitude
                rs[index] += delta
                gs[index] += delta
                bs[index] += delta
            }
        }
    }

    private fun applyVignette(
        rs: FloatArray,
        gs: FloatArray,
        bs: FloatArray,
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
            val ny = (yOffset + y + 0.5f - halfHeight) / halfHeight
            val dy2 = ny * ny
            for (x in 0 until width) {
                val index = rowStart + x
                if (index >= total) break
                val distance2 = (dx2[x] + dy2).coerceIn(0f, 1f)
                val factor = 1f - amount * distance2
                rs[index] *= factor
                gs[index] *= factor
                bs[index] *= factor
            }
        }
    }
}
