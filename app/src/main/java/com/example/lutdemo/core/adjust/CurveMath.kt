package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.ToneCurve
import kotlin.math.sqrt

/**
 * 色调曲线的数学部分：单调三次 Hermite 插值（Fritsch–Carlson）。
 *
 * - 输入 / 输出都用 0..1 归一化
 * - 不会在控制点之间产生过冲，拖拽控制点曲线也保持平滑
 * - 可以生成 256 级查表（LUT），逐像素处理时直接查表 + 线性插值
 */
object CurveMath {

    const val TABLE_SIZE = 256

    /**
     * 生成 256 级查找表：`table[i]` = 输入 `i / 255` 对应的输出（0..1）。
     * 控制点不足 2 个时返回恒等表。
     */
    fun table(points: List<CurvePoint>): FloatArray {
        val out = FloatArray(TABLE_SIZE)
        val clean = ToneCurve.sanitize(points)
        if (clean.size < 2) {
            for (i in 0 until TABLE_SIZE) out[i] = i / 255f
            return out
        }
        val xs = FloatArray(clean.size) { clean[it].x }
        val ys = FloatArray(clean.size) { clean[it].y }
        val tangents = tangents(xs, ys)
        for (i in 0 until TABLE_SIZE) {
            out[i] = evaluateInternal(xs, ys, tangents, i / 255f)
        }
        return out
    }

    /** 直接求值（测试与单点计算用） */
    fun evaluate(points: List<CurvePoint>, x: Float): Float {
        val table = table(points)
        return sample(table, x)
    }

    /** 在查表上做线性插值采样，`x` 为 0..1，返回 0..1 */
    fun sample(table: FloatArray, x: Float): Float {
        if (table.isEmpty()) return x
        if (x <= 0f) return table[0]
        if (x >= 1f) return table[table.size - 1]
        val pos = x * (table.size - 1)
        val i = pos.toInt().coerceAtMost(table.size - 2)
        val frac = pos - i
        return table[i] + (table[i + 1] - table[i]) * frac
    }

    /** 曲线是否为恒等（逐点采样比较，容忍浮点误差） */
    fun isIdentity(table: FloatArray): Boolean {
        for (i in 0 until TABLE_SIZE) {
            val expected = i / 255f
            if (kotlin.math.abs(table[i] - expected) > 1e-4f) return false
        }
        return true
    }

    /** 单调三次 Hermite 的切线（Fritsch–Carlson 约束） */
    private fun tangents(xs: FloatArray, ys: FloatArray): FloatArray {
        val n = xs.size
        val m = FloatArray(n)
        if (n == 2) {
            val slope = (ys[1] - ys[0]) / (xs[1] - xs[0]).coerceAtLeast(1e-6f)
            m[0] = slope
            m[1] = slope
            return m
        }
        val d = FloatArray(n - 1) {
            (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]).coerceAtLeast(1e-6f)
        }
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) {
            m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) * 0.5f
        }
        for (i in 0 until n - 1) {
            if (d[i] == 0f) {
                m[i] = 0f
                m[i + 1] = 0f
            } else {
                val a = m[i] / d[i]
                val b = m[i + 1] / d[i]
                val s = a * a + b * b
                if (s > 9f) {
                    val t = 3f / sqrt(s)
                    m[i] = t * a * d[i]
                    m[i + 1] = t * b * d[i]
                }
            }
        }
        return m
    }

    private fun evaluateInternal(xs: FloatArray, ys: FloatArray, m: FloatArray, rawX: Float): Float {
        val x = rawX.coerceIn(0f, 1f)
        val n = xs.size
        // 线性扫描（最多 8 个控制点，足够快）
        var seg = n - 2
        for (i in 0 until n - 1) {
            if (x <= xs[i + 1]) {
                seg = i
                break
            }
        }
        val x0 = xs[seg]
        val x1 = xs[seg + 1]
        val h = (x1 - x0).coerceAtLeast(1e-6f)
        val t = ((x - x0) / h).coerceIn(0f, 1f)
        val t2 = t * t
        val t3 = t2 * t
        val h00 = 2f * t3 - 3f * t2 + 1f
        val h10 = t3 - 2f * t2 + t
        val h01 = -2f * t3 + 3f * t2
        val h11 = t3 - t2
        val y = h00 * ys[seg] + h10 * h * m[seg] + h01 * ys[seg + 1] + h11 * h * m[seg + 1]
        return y.coerceIn(0f, 1f)
    }
}
