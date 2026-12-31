package com.example.lutdemo.core.adjust

import android.graphics.Bitmap
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.FilmEffects
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 空间滤波类效果（需要像素邻域）：锐化、清晰度、去雾、降噪，以及胶片氛围里的
 * 辉光、柔焦、色差。
 *
 * 实现：
 * - 大半径盒式模糊（清晰度 / 去雾 / 辉光 / 柔焦共用）+ 小半径 3×3 盒式模糊（锐化 / 降噪）
 *   都用「水平可分离 + 垂直滑动窗口」的 O(1) 方式算，不随半径增大而变慢；
 * - 核心 [processBand] 只处理一段连续行，输入缓冲上下各带 halo 行（边界已按 clamp 复制），
 *   大图按条带调用，内存 ≈ 一条带 + 模糊缓冲；
 * - 纯 Kotlin 数组运算，JVM 单元测试直接调 [processArray] 验证。
 */
object SpatialEffects {

    /** 归一化后的处理参数（0..1，清晰度 / 去雾为 -1..1） */
    class Params internal constructor(
        val sharpen: Float,
        val clarity: Float,
        val dehaze: Float,
        val denoise: Float,
        val texture: Float,
        val glow: Float,
        val softFocus: Float,
        val chroma: Float,
        val largeRadius: Int
    ) {
        val usesLarge: Boolean
            get() = clarity != 0f || dehaze != 0f || glow != 0f || softFocus != 0f
        val usesSmall: Boolean
            get() = denoise != 0f || sharpen != 0f || texture != 0f
    }

    fun isNeutral(detail: DetailAdjustments, film: FilmEffects): Boolean =
        detail.isNeutral && film.isNeutral

    /**
     * 按图像短边计算模糊半径（短边的 1.2%），保证预览与导出原图观感一致。
     * 所有效果都为中性时返回 null。
     */
    fun paramsFor(detail: DetailAdjustments, film: FilmEffects, shortSide: Float): Params? {
        val neutralFilm = film.glow == 0f && film.softFocus == 0f && film.chroma == 0f
        if (detail.isNeutral && neutralFilm) return null
        return Params(
            sharpen = detail.sharpen.coerceIn(0f, 100f) / 100f,
            clarity = detail.clarity.coerceIn(-100f, 100f) / 100f,
            dehaze = detail.dehaze.coerceIn(-100f, 100f) / 100f,
            denoise = detail.denoise.coerceIn(0f, 100f) / 100f,
            texture = detail.texture.coerceIn(-100f, 100f) / 100f,
            glow = film.glow.coerceIn(0f, 100f) / 100f,
            softFocus = film.softFocus.coerceIn(0f, 100f) / 100f,
            chroma = film.chroma.coerceIn(0f, 100f) / 100f,
            largeRadius = max(1, (shortSide * 0.012f).roundToInt())
        )
    }

    /** 纯数组版本：返回处理后的新数组（不修改入参），用于单元测试与小图 */
    fun processArray(pixels: IntArray, width: Int, height: Int, params: Params): IntArray {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return pixels.copyOf()
        val halo = max(1, params.largeRadius)
        val totalRows = height + 2 * halo
        val padded = IntArray(totalRows * width)
        for (row in 0 until totalRows) {
            val sy = (row - halo).coerceIn(0, height - 1)
            System.arraycopy(pixels, sy * width, padded, row * width, width)
        }
        val dst = IntArray(width * height)
        processBand(padded, width, height, halo, dst, params)
        return dst
    }

    /** 位图版本：就地处理，按条带处理控制内存；需要可变位图 */
    fun apply(bitmap: Bitmap, detail: DetailAdjustments, film: FilmEffects) {
        val params = paramsFor(detail, film, min(bitmap.width, bitmap.height).toFloat()) ?: return
        val target = if (bitmap.isMutable) bitmap else {
            bitmap.copy(Bitmap.Config.ARGB_8888, true) ?: return
        }
        val width = target.width
        val height = target.height
        val halo = max(1, params.largeRadius)
        val bandRows = max(1, 1_000_000 / width)
        val srcBuf = IntArray((bandRows + 2 * halo) * width)
        val dstBuf = IntArray(bandRows * width)

        var y = 0
        while (y < height) {
            val rows = min(bandRows, height - y)
            val totalRows = rows + 2 * halo
            for (j in 0 until totalRows) {
                val gy = (y + j - halo).coerceIn(0, height - 1)
                target.getPixels(srcBuf, j * width, width, 0, gy, width, 1)
            }
            processBand(srcBuf, width, rows, halo, dstBuf, params)
            target.setPixels(dstBuf, 0, width, 0, y, width, rows)
            y += rows
        }
    }

    /**
     * 核心：处理一个行条带。
     *
     * @param src      输入像素，(outRows + 2*halo) 行，第 0 行对应输出第 0 行上方 halo 行
     * @param outRows  本段输出行数
     * @param halo     上下 halo 行数，必须 >= max(1, largeRadius)
     * @param dst      输出 outRows 行
     */
    private fun processBand(
        src: IntArray,
        width: Int,
        outRows: Int,
        halo: Int,
        dst: IntArray,
        p: Params
    ) {
        val totalRows = outRows + 2 * halo
        val r = p.largeRadius
        val denom = ((2 * r + 1) * (2 * r + 1)).toFloat()

        val lR = if (p.usesLarge) IntArray(totalRows * width) else null
        val lG = if (p.usesLarge) IntArray(totalRows * width) else null
        val lB = if (p.usesLarge) IntArray(totalRows * width) else null
        if (p.usesLarge) horizontalSums(src, width, totalRows, r, lR!!, lG!!, lB!!)

        val sR = if (p.usesSmall) IntArray(totalRows * width) else null
        val sG = if (p.usesSmall) IntArray(totalRows * width) else null
        val sB = if (p.usesSmall) IntArray(totalRows * width) else null
        if (p.usesSmall) horizontalSums(src, width, totalRows, 1, sR!!, sG!!, sB!!)

        val winR = IntArray(width)
        val winG = IntArray(width)
        val winB = IntArray(width)
        if (p.usesLarge) {
            for (row in (halo - r)..(halo + r)) {
                addRow(lR!!, lG!!, lB!!, row, width, winR, winG, winB, 1)
            }
        }

        val rowR = IntArray(width)
        val rowG = IntArray(width)
        val rowB = IntArray(width)
        val chromaK = p.chroma * 0.04f
        val halfWidth = width / 2f

        for (i in 0 until outRows) {
            if (p.usesLarge && i > 0) {
                val addIdx = halo + i + r
                val remIdx = halo + i - r - 1
                if (addIdx < totalRows) addRow(lR!!, lG!!, lB!!, addIdx, width, winR, winG, winB, 1)
                if (remIdx >= 0) addRow(lR!!, lG!!, lB!!, remIdx, width, winR, winG, winB, -1)
            }
            val centerRow = i + halo
            val smRow0 = (centerRow - 1) * width
            val smRow1 = centerRow * width
            val smRow2 = (centerRow + 1) * width
            val srcRow = centerRow * width

            for (x in 0 until width) {
                val color = src[srcRow + x]
                var cr = ((color shr 16) and 0xFF).toFloat()
                var cg = ((color shr 8) and 0xFF).toFloat()
                var cb = (color and 0xFF).toFloat()

                var smR = 0f
                var smG = 0f
                var smB = 0f
                if (p.usesSmall) {
                    smR = (sR!![smRow0 + x] + sR[smRow1 + x] + sR[smRow2 + x]) / 9f
                    smG = (sG!![smRow0 + x] + sG[smRow1 + x] + sG[smRow2 + x]) / 9f
                    smB = (sB!![smRow0 + x] + sB[smRow1 + x] + sB[smRow2 + x]) / 9f
                }
                var lgR = 0f
                var lgG = 0f
                var lgB = 0f
                if (p.usesLarge) {
                    lgR = winR[x] / denom
                    lgG = winG[x] / denom
                    lgB = winB[x] / denom
                }

                // 1) 降噪：向 3×3 均值靠拢，但只平滑低反差区域（边缘保持）
                if (p.denoise > 0f) {
                    val diff = abs(luma(cr, cg, cb) - luma(smR, smG, smB))
                    val edgeWeight = 1f - smoothStep(6f, 28f, diff)
                    val k = p.denoise * 0.85f * edgeWeight
                    cr += (smR - cr) * k
                    cg += (smG - cg) * k
                    cb += (smB - cb) * k
                }
                val baseR = cr
                val baseG = cg
                val baseB = cb

                // 2) 清晰度：中灰权重加权的局部对比度
                if (p.clarity != 0f) {
                    val lum = luma(cr, cg, cb)
                    val blurLum = luma(lgR, lgG, lgB)
                    val mid = (1f - abs(2f * lum / 255f - 1f)).coerceIn(0f, 1f)
                    val delta = (lum - blurLum) * p.clarity * 1.7f * (0.35f + 0.65f * mid)
                    cr += delta
                    cg += delta
                    cb += delta
                }

                // 3) 去雾（正值）/ 加雾（负值）
                if (p.dehaze > 0f) {
                    val dark = min(lgR, min(lgG, lgB)) / 255f
                    val t = (1f - 0.75f * p.dehaze * dark).coerceAtLeast(0.3f)
                    cr = 255f - (255f - cr) / t
                    cg = 255f - (255f - cg) / t
                    cb = 255f - (255f - cb) / t
                } else if (p.dehaze < 0f) {
                    val k = (-p.dehaze) * 0.5f
                    cr += (lgR * 0.55f + 100f - cr) * k
                    cg += (lgG * 0.55f + 100f - cg) * k
                    cb += (lgB * 0.55f + 100f - cb) * k
                }

                // 4) 辉光：高光溢出后 screen 叠加
                if (p.glow > 0f) {
                    val blurLum = luma(lgR, lgG, lgB) / 255f
                    val bright = smoothStep(0.55f, 1f, blurLum)
                    val k = p.glow * bright
                    if (k > 0f) {
                        cr = 255f - (255f - cr) * (255f - lgR * k) / 255f
                        cg = 255f - (255f - cg) * (255f - lgG * k) / 255f
                        cb = 255f - (255f - cb) * (255f - lgB * k) / 255f
                    }
                }

                // 5) 柔焦：整体与模糊版本混合
                if (p.softFocus > 0f) {
                    val k = p.softFocus * 0.65f
                    cr += (lgR - cr) * k
                    cg += (lgG - cg) * k
                    cb += (lgB - cb) * k
                }

                // 5.5) 纹理：高频细纹反差（3×3 邻域差），与清晰度的中频局部对比分离
                if (p.texture != 0f) {
                    val lum = luma(cr, cg, cb)
                    val smLum = luma(smR, smG, smB)
                    val delta = (lum - smLum) * p.texture * 1.25f
                    cr += delta
                    cg += delta
                    cb += delta
                }

                // 6) 锐化：USM（原图 - 3×3 模糊）
                if (p.sharpen > 0f) {
                    val k = p.sharpen * 1.4f
                    cr += (baseR - smR) * k
                    cg += (baseG - smG) * k
                    cb += (baseB - smB) * k
                }

                rowR[x] = cr.coerceIn(0f, 255f).toInt()
                rowG[x] = cg.coerceIn(0f, 255f).toInt()
                rowB[x] = cb.coerceIn(0f, 255f).toInt()
            }

            val dstRow = i * width
            if (p.chroma > 0f) {
                // 7) 色差：R / B 沿半径方向反向偏移，中心不偏移
                for (x in 0 until width) {
                    val shift = chromaK * (x - halfWidth)
                    val xr = (x + shift).roundToInt().coerceIn(0, width - 1)
                    val xb = (x - shift).roundToInt().coerceIn(0, width - 1)
                    val alpha = src[srcRow + x] and 0xFF000000.toInt()
                    dst[dstRow + x] = alpha or (rowR[xr] shl 16) or (rowG[x] shl 8) or rowB[xb]
                }
            } else {
                for (x in 0 until width) {
                    val alpha = src[srcRow + x] and 0xFF000000.toInt()
                    dst[dstRow + x] = alpha or (rowR[x] shl 16) or (rowG[x] shl 8) or rowB[x]
                }
            }
        }
    }

    /** 逐行半径 radius 的水平滑动求和（边界 clamp 复制） */
    private fun horizontalSums(
        src: IntArray,
        width: Int,
        totalRows: Int,
        radius: Int,
        outR: IntArray,
        outG: IntArray,
        outB: IntArray
    ) {
        for (row in 0 until totalRows) {
            val base = row * width
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -radius..radius) {
                val x = k.coerceIn(0, width - 1)
                val c = src[base + x]
                sr += (c shr 16) and 0xFF
                sg += (c shr 8) and 0xFF
                sb += c and 0xFF
            }
            outR[base] = sr
            outG[base] = sg
            outB[base] = sb
            for (x in 1 until width) {
                val addX = (x + radius).coerceAtMost(width - 1)
                val remX = (x - radius - 1).coerceAtLeast(0)
                val ca = src[base + addX]
                val cr = src[base + remX]
                sr += ((ca shr 16) and 0xFF) - ((cr shr 16) and 0xFF)
                sg += ((ca shr 8) and 0xFF) - ((cr shr 8) and 0xFF)
                sb += (ca and 0xFF) - (cr and 0xFF)
                outR[base + x] = sr
                outG[base + x] = sg
                outB[base + x] = sb
            }
        }
    }

    private fun addRow(
        r: IntArray,
        g: IntArray,
        b: IntArray,
        row: Int,
        width: Int,
        winR: IntArray,
        winG: IntArray,
        winB: IntArray,
        sign: Int
    ) {
        val base = row * width
        for (x in 0 until width) {
            winR[x] += sign * r[base + x]
            winG[x] += sign * g[base + x]
            winB[x] += sign * b[base + x]
        }
    }

    private fun luma(r: Float, g: Float, b: Float): Float = 0.2126f * r + 0.7152f * g + 0.0722f * b

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
