package com.example.lutdemo.core.ai

import com.example.lutdemo.core.adjust.CurveMath
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.FilmEffects
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import com.example.lutdemo.core.params.SplitTone
import com.example.lutdemo.core.params.ToneCurve
import kotlin.math.roundToInt

/**
 * 把 AI 方案翻译成客户端参数（唯一落地点），以及 AI 强度混合。
 *
 * 这里只做「参数层」的事：不碰像素、不碰原图、不碰导出链路，
 * 因此 AI 功能与已有的近无损 / RAW 16bit 管线天然兼容。
 */
object AiApply {

    data class Outcome(val params: EditParams, val nextMaskId: Long)

    /**
     * 生成目标参数。
     *
     * @param lutPath      AI 推荐的 LUT id 解析出的本机路径；null 表示保留当前 LUT
     * @param startMaskId  新蒙版可用 id（由 ViewModel 维护，避免与现有蒙版撞号）
     */
    fun build(variant: AiVariant, base: EditParams, lutPath: String?, startMaskId: Long): Outcome {
        var maskId = startMaskId
        var masks = base.localMasks
        val subject = variant.subject
        if (subject != null && subject.isValid && !subject.adjustments.isNeutral) {
            val w = subject.right - subject.left
            val h = subject.bottom - subject.top
            masks = masks + LocalMask(
                id = maskId++,
                type = MaskType.RADIAL,
                name = "AI ${subject.label}",
                centerU = (subject.left + subject.right) / 2f,
                centerV = (subject.top + subject.bottom) / 2f,
                radiusU = (w / 2f * 1.3f).coerceIn(0.03f, 0.9f),
                radiusV = (h / 2f * 1.3f).coerceIn(0.03f, 0.9f),
                invert = subject.invert,
                feather = 0.65f,
                density = 0.9f,
                adjustments = subject.adjustments
            )
        }
        val curve = if (variant.curve.isNotEmpty()) {
            base.toneCurve.copy(master = ToneCurve.sanitize(variant.curve))
        } else base.toneCurve
        var geometry = base.geometry
        if (variant.crop != null && variant.crop.isValid) {
            geometry = geometry.copy(crop = variant.crop)
        }
        if (variant.straighten != 0f) {
            geometry = geometry.copy(straighten = variant.straighten)
        }
        val target = base.copy(
            lutPath = lutPath ?: base.lutPath,
            lutStrength = if (lutPath != null) variant.lutStrength.coerceIn(0f, 1f) else base.lutStrength,
            adjustments = variant.adjustments,
            toneCurve = curve,
            hsl = variant.hsl,
            colorGrading = variant.colorGrading,
            detail = variant.detail,
            film = variant.film,
            geometry = geometry.normalized(),
            localMasks = masks
        )
        return Outcome(target, maskId)
    }

    /**
     * AI 强度混合：0 = 回到套用前，1 = 完整方案。
     * 数值类参数线性插值；结构类（LUT / 裁剪 / 新增蒙版）在强度过半后生效，
     * 避免滑杆移动时反复增删蒙版。
     */
    fun blend(base: EditParams, target: EditParams, t: Float): EditParams {
        val k = t.coerceIn(0f, 1f)
        if (k <= 0.001f) return base
        if (k >= 0.999f) return target
        fun l(a: Float, b: Float): Float = a + (b - a) * k
        val structural = k > 0.5f
        val ba = base.adjustments
        val ra = target.adjustments
        return base.copy(
            lutPath = if (structural) target.lutPath else base.lutPath,
            lutStrength = if (structural) target.lutStrength else base.lutStrength,
            adjustments = Adjustments(
                brightness = l(ba.brightness, ra.brightness),
                exposure = l(ba.exposure, ra.exposure),
                contrast = l(ba.contrast, ra.contrast),
                highlights = l(ba.highlights, ra.highlights),
                shadows = l(ba.shadows, ra.shadows),
                whites = l(ba.whites, ra.whites),
                blacks = l(ba.blacks, ra.blacks),
                temperature = l(ba.temperature, ra.temperature),
                tint = l(ba.tint, ra.tint),
                vibrance = l(ba.vibrance, ra.vibrance),
                saturation = l(ba.saturation, ra.saturation),
                vignette = l(ba.vignette, ra.vignette),
                grain = l(ba.grain, ra.grain),
                grainSize = l(ba.grainSize, ra.grainSize)
            ),
            toneCurve = blendCurve(base.toneCurve, target.toneCurve, k),
            hsl = blendHsl(base.hsl, target.hsl, k),
            colorGrading = blendGrading(base.colorGrading, target.colorGrading, k),
            detail = DetailAdjustments(
                sharpen = l(base.detail.sharpen, target.detail.sharpen),
                clarity = l(base.detail.clarity, target.detail.clarity),
                dehaze = l(base.detail.dehaze, target.detail.dehaze),
                denoise = l(base.detail.denoise, target.detail.denoise),
                texture = l(base.detail.texture, target.detail.texture)
            ),
            film = FilmEffects(
                glow = l(base.film.glow, target.film.glow),
                lightLeak = l(base.film.lightLeak, target.film.lightLeak),
                softFocus = l(base.film.softFocus, target.film.softFocus),
                chroma = l(base.film.chroma, target.film.chroma)
            ),
            geometry = if (structural) target.geometry else base.geometry,
            localMasks = if (structural) target.localMasks else base.localMasks
        )
    }

    private fun blendHsl(a: HslAdjustments, b: HslAdjustments, t: Float): HslAdjustments {
        fun mix(x: HslBand, y: HslBand) = HslBand(
            hue = x.hue + (y.hue - x.hue) * t,
            saturation = x.saturation + (y.saturation - x.saturation) * t,
            luminance = x.luminance + (y.luminance - x.luminance) * t
        )
        var out = HslAdjustments()
        for (color in HslColor.entries) out = out.withBand(color, mix(a.band(color), b.band(color)))
        return out
    }

    private fun blendGrading(a: ColorGrading, b: ColorGrading, t: Float): ColorGrading {
        fun mix(x: SplitTone, y: SplitTone): SplitTone = if (y.saturation <= 0f) x else SplitTone(
            hue = if (x.saturation <= 0f) y.hue else x.hue + (y.hue - x.hue) * t,
            saturation = x.saturation + (y.saturation - x.saturation) * t
        )
        return ColorGrading(
            shadows = mix(a.shadows, b.shadows),
            midtones = mix(a.midtones, b.midtones),
            highlights = mix(a.highlights, b.highlights),
            balance = a.balance + (b.balance - a.balance) * t
        )
    }

    private fun blendCurve(a: ToneCurve, b: ToneCurve, t: Float): ToneCurve {
        fun mix(pa: List<CurvePoint>, pb: List<CurvePoint>): List<CurvePoint> {
            val ta = CurveMath.table(pa)
            val tb = CurveMath.table(pb)
            val points = ArrayList<CurvePoint>(8)
            for (i in 0..7) {
                val x = i / 7f
                val idx = (x * 255f).roundToInt().coerceIn(0, 255)
                points += CurvePoint(x, (ta[idx] + (tb[idx] - ta[idx]) * t).coerceIn(0f, 1f))
            }
            return ToneCurve.sanitize(points)
        }
        return ToneCurve(
            master = mix(a.master, b.master),
            red = mix(a.red, b.red),
            green = mix(a.green, b.green),
            blue = mix(a.blue, b.blue)
        )
    }
}
