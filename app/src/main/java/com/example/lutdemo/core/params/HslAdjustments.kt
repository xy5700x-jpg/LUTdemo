package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable

/**
 * 单一色系的 HSL 调整：每项 -100..100（0 为不调整）。
 */
@Serializable
data class HslBand(
    /** 色相偏移 -100..100（映射到约 ±30°） */
    val hue: Float = 0f,
    /** 饱和度 -100..100（-100 去色，+100 加倍） */
    val saturation: Float = 0f,
    /** 明度 -100..100 */
    val luminance: Float = 0f
) {
    val isNeutral: Boolean get() = hue == 0f && saturation == 0f && luminance == 0f
}

/**
 * 八个色系（与 Lightroom / Snapseed 的 HSL 面板一致）。
 *
 * @param centerHue 色相环上的中心角度（0..360）
 */
@Serializable
enum class HslColor(val centerHue: Float, val label: String) {
    RED(0f, "红"),
    ORANGE(30f, "橙"),
    YELLOW(60f, "黄"),
    GREEN(120f, "绿"),
    AQUA(180f, "青"),
    BLUE(240f, "蓝"),
    PURPLE(285f, "紫"),
    MAGENTA(330f, "洋红")
}

/**
 * 混色器：八色系 × 色相/饱和度/明度。
 *
 * 每个像素按色相落在哪些色系上做平滑加权，再叠加对应调整量，
 * 相邻色系之间自然过渡，不会有硬边。
 */
@Serializable
data class HslAdjustments(
    val red: HslBand = HslBand(),
    val orange: HslBand = HslBand(),
    val yellow: HslBand = HslBand(),
    val green: HslBand = HslBand(),
    val aqua: HslBand = HslBand(),
    val blue: HslBand = HslBand(),
    val purple: HslBand = HslBand(),
    val magenta: HslBand = HslBand()
) {
    fun band(color: HslColor): HslBand = when (color) {
        HslColor.RED -> red
        HslColor.ORANGE -> orange
        HslColor.YELLOW -> yellow
        HslColor.GREEN -> green
        HslColor.AQUA -> aqua
        HslColor.BLUE -> blue
        HslColor.PURPLE -> purple
        HslColor.MAGENTA -> magenta
    }

    fun withBand(color: HslColor, band: HslBand): HslAdjustments = when (color) {
        HslColor.RED -> copy(red = band)
        HslColor.ORANGE -> copy(orange = band)
        HslColor.YELLOW -> copy(yellow = band)
        HslColor.GREEN -> copy(green = band)
        HslColor.AQUA -> copy(aqua = band)
        HslColor.BLUE -> copy(blue = band)
        HslColor.PURPLE -> copy(purple = band)
        HslColor.MAGENTA -> copy(magenta = band)
    }

    /** 按枚举顺序取出全部 8 个色系（数组下标与 [HslColor.entries] 对应） */
    fun bands(): Array<HslBand> = arrayOf(red, orange, yellow, green, aqua, blue, purple, magenta)

    val isNeutral: Boolean
        get() = red.isNeutral && orange.isNeutral && yellow.isNeutral && green.isNeutral &&
            aqua.isNeutral && blue.isNeutral && purple.isNeutral && magenta.isNeutral

    companion object {
        val NEUTRAL = HslAdjustments()
    }
}
