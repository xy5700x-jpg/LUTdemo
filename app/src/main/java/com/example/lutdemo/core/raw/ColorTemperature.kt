package com.example.lutdemo.core.raw

/**
 * 粗略色温估算：由相机白平衡增益（cam_mul：R/G/B 通道增益）反推「机内白平衡对应的色温」。
 *
 * 相机白平衡的假设是：增益作用后中性灰的 R' = G' = B'。因此场景白在传感器线性空间的
 * 相对值为 (g/r, 1, g/b)，把它当作 sRGB 线性白点换算到 XYZ → xy，再用 McCamy 近似
 * 公式求相关色温。结果是近似值（不同厂商的 cam_mul 归一化 / 色彩矩阵不同），只用于
 * 在 RAW 信息栏给用户一个「机内白平衡 ≈ xxxxK」的参考。
 */
object ColorTemperature {

    fun fromGains(r: Float, g: Float, b: Float): Int? {
        if (r <= 0f || g <= 0f || b <= 0f) return null
        val rl = (g / r).toDouble()
        val gl = 1.0
        val bl = (g / b).toDouble()
        val x = 0.4124 * rl + 0.3576 * gl + 0.1805 * bl
        val y = 0.2126 * rl + 0.7152 * gl + 0.0722 * bl
        val z = 0.0193 * rl + 0.1192 * gl + 0.9505 * bl
        val sum = x + y + z
        if (sum <= 1e-9) return null
        val cx = x / sum
        val cy = y / sum
        val n = (cx - 0.3320) / (0.1858 - cy)
        val cct = 449.0 * n * n * n + 3525.0 * n * n + 6823.3 * n + 5520.33
        if (cct.isNaN() || cct <= 0.0) return null
        return cct.coerceIn(1500.0, 15000.0).toInt()
    }
}
