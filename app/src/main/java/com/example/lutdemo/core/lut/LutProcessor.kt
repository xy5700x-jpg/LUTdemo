package com.example.lutdemo.core.lut

/**
 * 3D LUT 映射器（CPU 实现，三线性插值）。
 *
 * 直接在 [IntArray] 像素缓冲上就地运算：
 * - 不产生额外 Bitmap 拷贝，便于处理大图时不 OOM
 * - 每个通道的输入坐标 / 插值权重预先按 0..255 建表，循环内只有查表和加乘
 *
 * 输出与原图按 [strength] 线性混合：`out = src*(1-strength) + lut(src)*strength`。
 */
object LutProcessor {

    /**
     * 对像素数组就地应用 3D LUT。
     *
     * @param pixels   ARGB_8888 格式的像素数组（in-place 修改，保留原有 alpha）
     * @param lut      已解析的 3D LUT
     * @param strength LUT 强度 0f..1f，0 表示不处理
     * @param count    只处理前 count 个像素（大图分条复用一个缓冲区时用）
     */
    fun mapPixels(pixels: IntArray, lut: CubeLut, strength: Float, count: Int = pixels.size) {
        val amount = strength.coerceIn(0f, 1f)
        if (amount <= 0f) return

        val n = lut.size
        val data = lut.data
        val planeSize = n * n
        val bStep = planeSize * 3
        val gStep = n * 3
        val rStep = 3

        // 三个通道各自把 0..255 映射到 LUT 网格坐标与插值权重
        val rAxis = AxisMap(n, lut.domainMin[0], lut.domainMax[0])
        val gAxis = AxisMap(n, lut.domainMin[1], lut.domainMax[1])
        val bAxis = AxisMap(n, lut.domainMin[2], lut.domainMax[2])

        val inverseAmount = 1f - amount
        val end = count.coerceIn(0, pixels.size)

        for (index in 0 until end) {
            val color = pixels[index]
            val srcR = (color shr 16) and 0xFF
            val srcG = (color shr 8) and 0xFF
            val srcB = color and 0xFF

            val r0 = rAxis.cell[srcR]
            val g0 = gAxis.cell[srcG]
            val b0 = bAxis.cell[srcB]
            val fr = rAxis.frac[srcR]
            val fg = gAxis.frac[srcG]
            val fb = bAxis.frac[srcB]

            // 立方体的 8 个角在 data 中的偏移
            val base = b0 * bStep + g0 * gStep + r0 * rStep
            val c000 = base
            val c100 = base + rStep
            val c010 = base + gStep
            val c110 = base + gStep + rStep
            val c001 = base + bStep
            val c101 = base + bStep + rStep
            val c011 = base + bStep + gStep
            val c111 = base + bStep + gStep + rStep

            // 三次线性插值：先沿 R，再沿 G，最后沿 B
            val outR = interpolate(data, c000, c100, c010, c110, c001, c101, c011, c111, fr, fg, fb, 0)
            val outG = interpolate(data, c000, c100, c010, c110, c001, c101, c011, c111, fr, fg, fb, 1)
            val outB = interpolate(data, c000, c100, c010, c110, c001, c101, c011, c111, fr, fg, fb, 2)

            val lerpR = srcR * inverseAmount + outR * 255f * amount
            val lerpG = srcG * inverseAmount + outG * 255f * amount
            val lerpB = srcB * inverseAmount + outB * 255f * amount

            pixels[index] = (color and 0xFF000000.toInt()) or
                (toByte(lerpR) shl 16) or
                (toByte(lerpG) shl 8) or
                toByte(lerpB)
        }
    }

    /**
     * 对一个通道做三线性插值，返回 0f..1f 的输出值。
     * 参数较多但避免了任何对象分配。
     */
    private fun interpolate(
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

    /** 浮点四舍五入并夹到 0..255 */
    private fun toByte(value: Float): Int {
        val v = if (value <= 0f) 0 else if (value >= 255f) 255 else (value + 0.5f).toInt()
        return v
    }

    /**
     * 单通道轴映射表：把 0..255 的输入映射成 LUT 网格的下标 + 插值权重。
     * 考虑 domainMin/domainMax，支持非 0..1 输入域的 LUT。
     */
    private class AxisMap(size: Int, min: Float, max: Float) {
        val cell = IntArray(256)
        val frac = FloatArray(256)

        init {
            val lastCell = size - 2
            val range = if (max - min > 1e-6f) max - min else 1f
            for (i in 0..255) {
                val normalized = ((i / 255f) - min) / range
                val position = normalized * (size - 1)
                val cellIndex = position.toInt().coerceIn(0, lastCell)
                cell[i] = cellIndex
                frac[i] = (position - cellIndex).coerceIn(0f, 1f)
            }
        }
    }
}
