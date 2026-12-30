package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.core.params.SplitTone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 跨通道的颜色运算：
 * 自然饱和度 → 饱和度 → 八色系混色（HSL）→ 色彩分级（阴影/中间调/高光着色）。
 *
 * 输入是经过色调 LUT 之后的像素数组，运算在 0..1 浮点空间完成，最后夹回 0..255。
 * 纯 Kotlin，无 Android 依赖，方便单元测试。
 *
 * 性能说明：只有在参数非中性时才会创建实例；色系权重表是静态预计算的，
 * 逐像素只做表格查询与几次乘加，不会每像素重新算 8 次色相距离。
 */
class ColorOps private constructor(
    private val vibrance: Float,
    private val saturation: Float,
    private val hueShift: FloatArray,
    private val satAdjust: FloatArray,
    private val lumAdjust: FloatArray,
    private val shadowSat: Float,
    private val shadowChroma: FloatArray,
    private val midSat: Float,
    private val midChroma: FloatArray,
    private val highSat: Float,
    private val highChroma: FloatArray,
    private val balance: Float
) {
    private val hasSat = vibrance != 0f || saturation != 0f
    private val hasBands = (0 until BAND_COUNT).any {
        hueShift[it] != 0f || satAdjust[it] != 0f || lumAdjust[it] != 0f
    }
    private val hasGrading = shadowSat > 0f || midSat > 0f || highSat > 0f

    val isActive: Boolean get() = hasSat || hasBands || hasGrading

    /** 对前 [count] 个像素就地应用颜色运算 */
    fun apply(pixels: IntArray, count: Int) {
        val end = count.coerceIn(0, pixels.size)
        for (index in 0 until end) {
            val color = pixels[index]
            var r = ((color shr 16) and 0xFF) / 255f
            var g = ((color shr 8) and 0xFF) / 255f
            var b = (color and 0xFF) / 255f

            // 1) 自然饱和度 & 饱和度（围绕亮度灰缩放，保持明度观感）
            if (hasSat) {
                val gray = 0.2126f * r + 0.7152f * g + 0.0722f * b
                var factor = 1f
                if (vibrance != 0f) {
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val currentSat = if (maxC > 1e-4f) (maxC - minC) / maxC else 0f
                    factor *= 1f + vibrance * (1f - currentSat)
                }
                if (saturation != 0f) factor *= 1f + saturation
                if (factor < 0f) factor = 0f
                r = gray + (r - gray) * factor
                g = gray + (g - gray) * factor
                b = gray + (b - gray) * factor
            }

            // 2) 八色系混色
            if (hasBands) {
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val chroma = maxC - minC
                if (chroma > 1e-4f) {
                    val hue = hueDegrees(r, g, b, maxC, chroma)
                    val hi = hue.toInt().coerceIn(0, 359)
                    var wHue = 0f
                    var wSat = 0f
                    var wLum = 0f
                    for (band in 0 until BAND_COUNT) {
                        val w = BAND_WEIGHTS[band][hi]
                        if (w > 0f) {
                            wHue += w * hueShift[band]
                            wSat += w * satAdjust[band]
                            wLum += w * lumAdjust[band]
                        }
                    }
                    if (wHue != 0f || wSat != 0f || wLum != 0f) {
                        val l = (maxC + minC) * 0.5f
                        val s = if (l > 0.5f) {
                            chroma / (2f - maxC - minC).coerceAtLeast(1e-5f)
                        } else {
                            chroma / (maxC + minC).coerceAtLeast(1e-5f)
                        }
                        val newHue = ((hue + wHue * 30f) % 360f + 360f) % 360f
                        val newSat = (s * (1f + wSat)).coerceIn(0f, 1f)
                        val newLum = (l + wLum * 0.35f).coerceIn(0f, 1f)
                        val rgb = hslToRgb(newHue / 360f, newSat, newLum)
                        r = rgb[0]
                        g = rgb[1]
                        b = rgb[2]
                    }
                }
            }

            // 3) 色彩分级：按亮度把着色分配到阴影 / 中间调 / 高光
            if (hasGrading) {
                val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                // 平衡：正值把权重推向高光，负值推向阴影
                val shifted = (lum + balance * 0.25f).coerceIn(0f, 1f)
                val wShadow = (1f - 2f * shifted).coerceIn(0f, 1f)
                val wHigh = (2f * shifted - 1f).coerceIn(0f, 1f)
                val wMid = (1f - wShadow - wHigh).coerceIn(0f, 1f)
                if (shadowSat > 0f && wShadow > 0f) {
                    val k = wShadow * shadowSat
                    r += k * shadowChroma[0]; g += k * shadowChroma[1]; b += k * shadowChroma[2]
                }
                if (midSat > 0f && wMid > 0f) {
                    val k = wMid * midSat
                    r += k * midChroma[0]; g += k * midChroma[1]; b += k * midChroma[2]
                }
                if (highSat > 0f && wHigh > 0f) {
                    val k = wHigh * highSat
                    r += k * highChroma[0]; g += k * highChroma[1]; b += k * highChroma[2]
                }
            }

            pixels[index] = (color and 0xFF000000.toInt()) or
                (toByte(r) shl 16) or
                (toByte(g) shl 8) or
                toByte(b)
        }
    }

    /**
     * 浮点版本：直接对三个 0..1 的通道数组就地运算，不做 8bit 量化。
     * 运算步骤与 [apply] 完全一致，供高精度管线使用。
     */
    fun applyFloat(rs: FloatArray, gs: FloatArray, bs: FloatArray, count: Int) {
        val end = count.coerceIn(0, min(rs.size, min(gs.size, bs.size)))
        for (index in 0 until end) {
            var r = rs[index]
            var g = gs[index]
            var b = bs[index]

            if (hasSat) {
                val gray = 0.2126f * r + 0.7152f * g + 0.0722f * b
                var factor = 1f
                if (vibrance != 0f) {
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val currentSat = if (maxC > 1e-4f) (maxC - minC) / maxC else 0f
                    factor *= 1f + vibrance * (1f - currentSat)
                }
                if (saturation != 0f) factor *= 1f + saturation
                if (factor < 0f) factor = 0f
                r = gray + (r - gray) * factor
                g = gray + (g - gray) * factor
                b = gray + (b - gray) * factor
            }

            if (hasBands) {
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val chroma = maxC - minC
                if (chroma > 1e-4f) {
                    val hue = hueDegrees(r, g, b, maxC, chroma)
                    val hi = hue.toInt().coerceIn(0, 359)
                    var wHue = 0f
                    var wSat = 0f
                    var wLum = 0f
                    for (band in 0 until BAND_COUNT) {
                        val w = BAND_WEIGHTS[band][hi]
                        if (w > 0f) {
                            wHue += w * hueShift[band]
                            wSat += w * satAdjust[band]
                            wLum += w * lumAdjust[band]
                        }
                    }
                    if (wHue != 0f || wSat != 0f || wLum != 0f) {
                        val l = (maxC + minC) * 0.5f
                        val sat = if (l > 0.5f) {
                            chroma / (2f - maxC - minC).coerceAtLeast(1e-5f)
                        } else {
                            chroma / (maxC + minC).coerceAtLeast(1e-5f)
                        }
                        val newHue = ((hue + wHue * 30f) % 360f + 360f) % 360f
                        val newSat = (sat * (1f + wSat)).coerceIn(0f, 1f)
                        val newLum = (l + wLum * 0.35f).coerceIn(0f, 1f)
                        val rgb = hslToRgb(newHue / 360f, newSat, newLum)
                        r = rgb[0]
                        g = rgb[1]
                        b = rgb[2]
                    }
                }
            }

            if (hasGrading) {
                val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                val shifted = (lum + balance * 0.25f).coerceIn(0f, 1f)
                val wShadow = (1f - 2f * shifted).coerceIn(0f, 1f)
                val wHigh = (2f * shifted - 1f).coerceIn(0f, 1f)
                val wMid = (1f - wShadow - wHigh).coerceIn(0f, 1f)
                if (shadowSat > 0f && wShadow > 0f) {
                    val k = wShadow * shadowSat
                    r += k * shadowChroma[0]; g += k * shadowChroma[1]; b += k * shadowChroma[2]
                }
                if (midSat > 0f && wMid > 0f) {
                    val k = wMid * midSat
                    r += k * midChroma[0]; g += k * midChroma[1]; b += k * midChroma[2]
                }
                if (highSat > 0f && wHigh > 0f) {
                    val k = wHigh * highSat
                    r += k * highChroma[0]; g += k * highChroma[1]; b += k * highChroma[2]
                }
            }

            rs[index] = r
            gs[index] = g
            bs[index] = b
        }
    }

    companion object {

        /** 色系数量（与 [HslColor] 顺序一致） */
        val BAND_COUNT = HslColor.entries.size

        /** 着色幅度：避免高光/阴影染色过于夸张 */
        private const val GRADING_AMPLITUDE = 0.32f

        /**
         * 每个色系的色相权重表：`BAND_WEIGHTS[band][hue]`，
         * 距中心色相 45° 内线性衰减，相邻色系平滑重叠。
         */
        private val BAND_WEIGHTS: Array<FloatArray> = Array(BAND_COUNT) { band ->
            val center = HslColor.entries[band].centerHue
            FloatArray(360) { hue ->
                val diff = ((hue - center + 540f) % 360f) - 180f
                val distance = abs(diff)
                val w = 1f - distance / 45f
                if (w > 0f) w else 0f
            }
        }

        /** 参数全为中性时返回 null，调用方可以完全跳过颜色阶段 */
        fun from(adj: Adjustments, hsl: HslAdjustments, grading: ColorGrading): ColorOps? {
            val vibrance = (adj.vibrance / 100f).coerceIn(-1f, 1f)
            val saturation = (adj.saturation / 100f).coerceIn(-1f, 1f)
            if (vibrance == 0f && saturation == 0f && hsl.isNeutral && grading.isNeutral) return null

            val bands = hsl.bands()
            val hueShift = FloatArray(BAND_COUNT) { (bands[it].hue / 100f).coerceIn(-1f, 1f) }
            val satAdjust = FloatArray(BAND_COUNT) { (bands[it].saturation / 100f).coerceIn(-1f, 1f) }
            val lumAdjust = FloatArray(BAND_COUNT) { (bands[it].luminance / 100f).coerceIn(-1f, 1f) }

            val shadow = grading.shadows
            val mid = grading.midtones
            val high = grading.highlights

            return ColorOps(
                vibrance = vibrance,
                saturation = saturation,
                hueShift = hueShift,
                satAdjust = satAdjust,
                lumAdjust = lumAdjust,
                shadowSat = (shadow.saturation / 100f).coerceIn(0f, 1f),
                shadowChroma = chromaOf(shadow),
                midSat = (mid.saturation / 100f).coerceIn(0f, 1f),
                midChroma = chromaOf(mid),
                highSat = (high.saturation / 100f).coerceIn(0f, 1f),
                highChroma = chromaOf(high),
                balance = (grading.balance / 100f).coerceIn(-1f, 1f)
            ).takeIf { it.isActive }
        }

        /** 色相 + 饱和度 → 去掉亮度分量的纯色差向量（乘上着色幅度） */
        private fun chromaOf(tone: SplitTone): FloatArray {
            if (tone.saturation <= 0f) return FloatArray(3)
            val rgb = hsvToRgb(tone.hue, 1f, 1f)
            val luma = 0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]
            return floatArrayOf(
                (rgb[0] - luma) * GRADING_AMPLITUDE,
                (rgb[1] - luma) * GRADING_AMPLITUDE,
                (rgb[2] - luma) * GRADING_AMPLITUDE
            )
        }

        private fun hueDegrees(r: Float, g: Float, b: Float, maxC: Float, chroma: Float): Float {
            val sector = when (maxC) {
                r -> (g - b) / chroma
                g -> 2f + (b - r) / chroma
                else -> 4f + (r - g) / chroma
            }
            val deg = sector * 60f
            return ((deg % 360f) + 360f) % 360f
        }

        /** HSL → RGB，h / s / l 均为 0..1 */
        private fun hslToRgb(h: Float, s: Float, l: Float): FloatArray {
            if (s <= 0f) return floatArrayOf(l, l, l)
            val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
            val p = 2f * l - q
            return floatArrayOf(
                hueToChannel(p, q, h + 1f / 3f),
                hueToChannel(p, q, h),
                hueToChannel(p, q, h - 1f / 3f)
            )
        }

        private fun hueToChannel(p: Float, q: Float, t0: Float): Float {
            var t = t0
            if (t < 0f) t += 1f
            if (t > 1f) t -= 1f
            return when {
                t < 1f / 6f -> p + (q - p) * 6f * t
                t < 1f / 2f -> q
                t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
                else -> p
            }
        }

        /** HSV（h 0..360，s / v 0..1）→ RGB */
        private fun hsvToRgb(hue: Float, s: Float, v: Float): FloatArray {
            val h = ((hue % 360f) + 360f) % 360f
            val c = v * s
            val x = c * (1f - abs((h / 60f) % 2f - 1f))
            val m = v - c
            val (r1, g1, b1) = when {
                h < 60f -> Triple(c, x, 0f)
                h < 120f -> Triple(x, c, 0f)
                h < 180f -> Triple(0f, c, x)
                h < 240f -> Triple(0f, x, c)
                h < 300f -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            return floatArrayOf(r1 + m, g1 + m, b1 + m)
        }

        private fun toByte(value: Float): Int =
            if (value <= 0f) 0 else if (value >= 1f) 255 else (value * 255f + 0.5f).toInt().coerceIn(0, 255)
    }
}
