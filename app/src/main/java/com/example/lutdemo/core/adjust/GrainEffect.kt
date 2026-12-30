package com.example.lutdemo.core.adjust

import kotlin.math.roundToInt

/**
 * 胶片颗粒。
 *
 * - 噪声由整数哈希生成，**完全确定**：同一张图重复渲染 / 导出结果一致，不影响图片可复现性
 * - 颗粒单元大小按画面短边比例换算，因此预览（1440px）与导出（原图）看起来颗粒粗细一致
 * - 只修改 RGB，保留 alpha
 */
object GrainEffect {

    /** 最大颗粒幅度（相对 255 的比例）：强度 100 时约 ±28 级 */
    private const val MAX_AMPLITUDE = 0.11f

    /** 颗粒单元相对短边的基准比例：size=100 时约短边的 0.4% */
    private const val BASE_CELL_RATIO = 0.004f

    /**
     * 就地叠加颗粒。
     *
     * @param width      图像宽度
     * @param rows       本次处理的像素行数（大图分条处理时等于条高）
     * @param yOffset    本段第一行在整图中的行号
     * @param fullHeight 整图高度
     * @param amount     颗粒强度 0..100
     * @param sizePercent 颗粒大小 0..100
     */
    fun apply(
        pixels: IntArray,
        width: Int,
        rows: Int,
        yOffset: Int,
        fullHeight: Int,
        amount: Float,
        sizePercent: Float
    ) {
        val strength = (amount / 100f).coerceIn(0f, 1f)
        if (strength <= 0f || width <= 0 || rows <= 0) return

        val shortSide = minOf(width, fullHeight).coerceAtLeast(1)
        val cell = maxOf(1, (shortSide * (sizePercent.coerceIn(0f, 100f) / 100f) * BASE_CELL_RATIO).roundToInt())
        val amplitude = strength * MAX_AMPLITUDE * 255f
        val total = (width * rows).coerceAtMost(pixels.size)

        for (y in 0 until rows) {
            val rowStart = y * width
            if (rowStart >= total) break
            val cellY = (yOffset + y) / cell
            for (x in 0 until width) {
                val index = rowStart + x
                if (index >= total) break
                val noise = noise(x / cell, cellY)
                if (noise == 0f) continue
                val delta = noise * amplitude
                val color = pixels[index]
                val r = clampByte(((color shr 16) and 0xFF) + delta)
                val g = clampByte(((color shr 8) and 0xFF) + delta)
                val b = clampByte((color and 0xFF) + delta)
                pixels[index] = (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    /** 确定性噪声：返回 -1f..1f（同一坐标永远相同） */
    fun noise(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263 + 0x9E3779B9.toInt()
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        val unit = (h and 0xFFFF) / 32767.5f - 1f
        return unit
    }

    private fun clampByte(value: Float): Int = when {
        value <= 0f -> 0
        value >= 255f -> 255
        else -> (value + 0.5f).toInt()
    }
}
