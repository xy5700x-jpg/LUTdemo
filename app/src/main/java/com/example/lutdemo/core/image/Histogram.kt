package com.example.lutdemo.core.image

/**
 * 直方图数据：R / G / B / 亮度 四条 256 级分布，以及全局峰值（用于归一化画图）。
 */
class HistogramData(
    val red: IntArray,
    val green: IntArray,
    val blue: IntArray,
    val luminance: IntArray,
    val max: Int
)

/**
 * 直方图统计（纯 Kotlin，可单元测试）。
 */
object Histogram {

    const val BINS = 256

    /**
     * 从 ARGB 像素数组统计直方图。
     *
     * @param pixels 像素数组
     * @param count  参与统计的像素个数（默认整个数组）
     * @param step   采样步长：>1 时跳着统计，预览时大幅省时间
     */
    fun compute(pixels: IntArray, count: Int = pixels.size, step: Int = 1): HistogramData {
        val red = IntArray(BINS)
        val green = IntArray(BINS)
        val blue = IntArray(BINS)
        val luminance = IntArray(BINS)
        val stride = step.coerceAtLeast(1)
        val end = count.coerceIn(0, pixels.size)

        var i = 0
        while (i < end) {
            val color = pixels[i]
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            red[r]++
            green[g]++
            blue[b]++
            // 近似 Rec.709 亮度：54 / 183 / 19 ≈ 0.2126 / 0.7152 / 0.0722 的 256 倍
            val lum = ((54 * r + 183 * g + 19 * b) shr 8).coerceIn(0, BINS - 1)
            luminance[lum]++
            i += stride
        }

        var max = 1
        for (bin in 0 until BINS) {
            if (red[bin] > max) max = red[bin]
            if (green[bin] > max) max = green[bin]
            if (blue[bin] > max) max = blue[bin]
            if (luminance[bin] > max) max = luminance[bin]
        }
        return HistogramData(red, green, blue, luminance, max)
    }
}
