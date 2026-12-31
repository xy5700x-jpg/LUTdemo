package com.example.lutdemo.core.adjust

/**
 * 专业监视工具（纯 Kotlin 统计，Compose 侧只负责画）。
 *
 * - 波形图：按画面 x 分列、y 按亮度分箱，统计 R/G/B 三通道像素落点；
 * - 矢量示波器：把 RGB 转成 Cb/Cr 投到 64×64 网格，看肤色线与整体色偏；
 * - 过曝 / 欠曝斑马纹：按亮度阈值生成布尔网格，叠在预览上做警告。
 *
 * 与 [com.example.lutdemo.core.image.Histogram] 一样支持抽样步长，预览时不会拖慢渲染。
 */
/** 预览区叠加的监视模式 */
enum class ScopeMode(val label: String) {
    OFF("关闭"), WAVEFORM("波形图"), VECTORSCOPE("矢量示波器"), ZEBRA("过曝斑马纹")
}

object ScopeMonitor {

    const val GRID = 64

    data class Waveform(val columns: Int, val rows: Int, val red: IntArray, val green: IntArray, val blue: IntArray) {
        val max: Int
            get() {
                var m = 1
                for (i in red.indices) m = maxOf(m, red[i], green[i], blue[i])
                return m
            }
    }

    data class Vectorscope(val grid: Int, val bins: IntArray) {
        val max: Int get() = bins.maxOrNull()?.coerceAtLeast(1) ?: 1
    }

    data class Clipping(
        val overRatio: Float,
        val underRatio: Float,
        val samples: Int
    )

    fun waveform(
        pixels: IntArray,
        width: Int,
        height: Int,
        step: Int = 4,
        columns: Int = GRID,
        rows: Int = GRID
    ): Waveform {
        val cols = columns.coerceAtLeast(1)
        val rws = rows.coerceAtLeast(1)
        val red = IntArray(cols * rws)
        val green = IntArray(cols * rws)
        val blue = IntArray(cols * rws)
        if (width <= 0 || height <= 0) return Waveform(cols, rws, red, green, blue)
        val stride = step.coerceAtLeast(1)
        for (y in 0 until height step stride) {
            for (x in 0 until width step stride) {
                val c = pixels.getOrNull(y * width + x) ?: continue
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val col = (x * cols / width).coerceIn(0, cols - 1)
                put(red, col, r, cols, rws)
                put(green, col, g, cols, rws)
                put(blue, col, b, cols, rws)
            }
        }
        return Waveform(cols, rws, red, green, blue)
    }

    /** RGB → YCbCr 的色度平面，中心为中性灰，右上偏红、左下偏蓝 */
    fun vectorscope(pixels: IntArray, count: Int = pixels.size, step: Int = 4, grid: Int = GRID): Vectorscope {
        val n = grid.coerceAtLeast(1)
        val bins = IntArray(n * n)
        val stride = step.coerceAtLeast(1)
        val end = count.coerceIn(0, pixels.size)
        var i = 0
        while (i < end) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            // 归一化 Cb/Cr 到 -0.5..0.5
            val cb = -0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 0.5f * r - 0.418688f * g - 0.081312f * b
            val u = (0.5f + cb / 256f).coerceIn(0f, 0.999f)
            val v = (0.5f - cr / 256f).coerceIn(0f, 0.999f)
            bins[(v * n).toInt() * n + (u * n).toInt()]++
            i += stride
        }
        return Vectorscope(n, bins)
    }

    fun clipping(
        pixels: IntArray,
        count: Int = pixels.size,
        step: Int = 4,
        high: Int = 250,
        low: Int = 5
    ): Clipping {
        val stride = step.coerceAtLeast(1)
        val end = count.coerceIn(0, pixels.size)
        var over = 0
        var under = 0
        var samples = 0
        var i = 0
        while (i < end) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = (54 * r + 183 * g + 19 * b) shr 8
            if (lum >= high) over++
            if (lum <= low) under++
            samples++
            i += stride
        }
        if (samples == 0) return Clipping(0f, 0f, 0)
        return Clipping(over.toFloat() / samples, under.toFloat() / samples, samples)
    }

    /** 斑马纹布尔网格（64×64，按步长抽样；true = 该格过曝或欠曝） */
    fun zebra(
        pixels: IntArray,
        width: Int,
        height: Int,
        step: Int = 8,
        grid: Int = GRID,
        high: Int = 250,
        low: Int = 5
    ): BooleanArray {
        val n = grid.coerceAtLeast(1)
        val out = BooleanArray(n * n)
        if (width <= 0 || height <= 0) return out
        val stride = step.coerceAtLeast(1)
        for (y in 0 until height step stride) {
            for (x in 0 until width step stride) {
                val c = pixels.getOrNull(y * width + x) ?: continue
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = (54 * r + 183 * g + 19 * b) shr 8
                if (lum >= high || lum <= low) {
                    val gx = (x * n / width).coerceIn(0, n - 1)
                    val gy = (y * n / height).coerceIn(0, n - 1)
                    out[gy * n + gx] = true
                }
            }
        }
        return out
    }

    private fun put(bins: IntArray, col: Int, channelValue: Int, cols: Int, rows: Int) {
        // 波形图纵轴：255 在顶行，0 在底行
        val row = (rows - 1) - (channelValue * rows / 256).coerceIn(0, rows - 1)
        bins[row * cols + col]++
    }
}
