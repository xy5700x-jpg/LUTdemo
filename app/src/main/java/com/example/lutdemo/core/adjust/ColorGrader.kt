package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments

/**
 * 调色管线：LUT 之后的逐像素调整。
 *
 * 处理顺序：亮度 → 对比度 → 高光/阴影/白场/黑场 → 饱和度 → 色温 → 色调 → 暗角。
 * 直接在像素数组上就地运算，单次遍历完成，不产生中间 Bitmap。
 */
object ColorGrader {

    /**
     * 就地应用全部基础调整。
     *
     * @param pixels     ARGB_8888 像素数组
     * @param width      图像宽度（暗角需要坐标）
     * @param height     本次处理的像素行数（大图分条处理时等于条高）
     * @param adj        调整参数，全部为中性值时直接返回
     * @param yOffset    本段第一行在整图中的行号（分条处理用，暗角取全局坐标）
     * @param fullHeight 整图高度（暗角归一化用）
     */
    fun apply(
        pixels: IntArray,
        width: Int,
        height: Int,
        adj: Adjustments,
        yOffset: Int = 0,
        fullHeight: Int = height
    ) {
        if (adj.isNeutral || width <= 0 || height <= 0) return

        // 亮度：-100..100 映射到 -80..80 的加性偏移
        val brightnessOffset = adj.brightness / 100f * 80f
        // 对比度：0..2 倍，围绕 128 中灰缩放
        val contrastFactor = 1f + adj.contrast / 100f
        // 饱和度：0..2 倍，向亮度灰插值
        val saturationFactor = 1f + adj.saturation / 100f
        // 色温：暖色加红减蓝
        val temperatureOffset = adj.temperature / 100f * 30f
        // 色调：正值偏品红（减绿），负值偏绿
        val tintOffset = adj.tint / 100f * 30f
        // 暗角：0..100 映射到 0..0.9 的最大压暗比例
        val vignetteAmount = adj.vignette.coerceIn(0f, 100f) / 100f * 0.9f

        // 高光 / 阴影 / 白场 / 黑场：分区亮度调整，幅度保守
        val highlightsOffset = adj.highlights / 100f * 40f
        val shadowsOffset = adj.shadows / 100f * 40f
        val whitesOffset = adj.whites / 100f * 30f
        val blacksOffset = adj.blacks / 100f * 30f
        val useHighlights = highlightsOffset != 0f
        val useShadows = shadowsOffset != 0f
        val useWhites = whitesOffset != 0f
        val useBlacks = blacksOffset != 0f

        // 暗角：预先算好每列的水平距离平方，逐行再加垂直分量，避免每像素开方
        val halfWidth = width / 2f
        val halfHeight = fullHeight / 2f
        val dx2 = FloatArray(width)
        for (x in 0 until width) {
            val nx = (x + 0.5f - halfWidth) / halfWidth
            dx2[x] = nx * nx
        }

        val useVignette = vignetteAmount > 0f && width > 1 && height > 1

        for (y in 0 until height) {
            val ny = ((y + yOffset) + 0.5f - halfHeight) / halfHeight
            val dy2 = ny * ny
            val rowStart = y * width
            for (x in 0 until width) {
                val index = rowStart + x
                val color = pixels[index]
                var r = ((color shr 16) and 0xFF).toFloat()
                var g = ((color shr 8) and 0xFF).toFloat()
                var b = (color and 0xFF).toFloat()

                // 1) 亮度
                if (brightnessOffset != 0f) {
                    r += brightnessOffset
                    g += brightnessOffset
                    b += brightnessOffset
                }
                // 2) 对比度
                if (contrastFactor != 1f) {
                    r = (r - 128f) * contrastFactor + 128f
                    g = (g - 128f) * contrastFactor + 128f
                    b = (b - 128f) * contrastFactor + 128f
                }
                // 2.5) 高光 / 阴影 / 白场 / 黑场（按亮度平滑分区，避免硬边界断层）
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                if (useHighlights) {
                    val w = smoothstep(128f, 230f, lum)
                    r += highlightsOffset * w; g += highlightsOffset * w; b += highlightsOffset * w
                }
                if (useShadows) {
                    val w = smoothstep(128f, 25f, lum)
                    r += shadowsOffset * w; g += shadowsOffset * w; b += shadowsOffset * w
                }
                if (useWhites) {
                    val w = smoothstep(200f, 255f, lum)
                    r += whitesOffset * w; g += whitesOffset * w; b += whitesOffset * w
                }
                if (useBlacks) {
                    val w = smoothstep(55f, 0f, lum)
                    r += blacksOffset * w; g += blacksOffset * w; b += blacksOffset * w
                }
                // 3) 饱和度
                if (saturationFactor != 1f) {
                    val gray = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    r = gray + (r - gray) * saturationFactor
                    g = gray + (g - gray) * saturationFactor
                    b = gray + (b - gray) * saturationFactor
                }
                // 4) 色温
                if (temperatureOffset != 0f) {
                    r += temperatureOffset
                    b -= temperatureOffset
                }
                // 5) 色调
                if (tintOffset != 0f) {
                    r += tintOffset * 0.5f
                    b += tintOffset * 0.5f
                    g -= tintOffset
                }
                // 6) 暗角
                if (useVignette) {
                    val distance2 = (dx2[x] + dy2).coerceIn(0f, 1f)
                    val factor = 1f - vignetteAmount * distance2
                    r *= factor
                    g *= factor
                    b *= factor
                }

                pixels[index] = (color and 0xFF000000.toInt()) or
                    (clampToByte(r) shl 16) or
                    (clampToByte(g) shl 8) or
                    clampToByte(b)
            }
        }
    }

    /** 四舍五入并夹到 0..255 */
    private fun clampToByte(value: Float): Int = when {
        value <= 0f -> 0
        value >= 255f -> 255
        else -> (value + 0.5f).toInt()
    }

    /** Hermite 平滑阶跃；edge0 > edge1 时方向反转，用于暗部权重 */
    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
