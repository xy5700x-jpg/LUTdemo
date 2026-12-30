package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable

/**
 * 色调曲线上的控制点。
 *
 * x / y 都用 0..1 归一化：x 是输入亮度（左黑右白），y 是输出亮度（下黑上白）。
 * 使用列表而不是 Map 是为了保证序列化顺序固定、跨版本可用。
 */
@Serializable
data class CurvePoint(val x: Float = 0f, val y: Float = 0f)

/** 曲线通道：RGB 为总曲线，其余三个为单通道 */
@Serializable
enum class CurveChannel(val label: String) {
    RGB("RGB"), RED("红"), GREEN("绿"), BLUE("蓝")
}

/** 默认的恒等曲线（左下 → 右上） */
val IDENTITY_CURVE_POINTS: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))

/**
 * 四点曲线（RGB + 独立 R/G/B）。
 *
 * 每条曲线最多 [MAX_POINTS] 个控制点，至少 2 个；首尾点的 x 固定为 0 和 1。
 * 曲线求值采用单调三次 Hermite 插值（Fritsch–Carlson），不会出现过冲，
 * 拖拽控制点时曲线不会「甩出去」。
 */
@Serializable
data class ToneCurve(
    val master: List<CurvePoint> = IDENTITY_CURVE_POINTS,
    val red: List<CurvePoint> = IDENTITY_CURVE_POINTS,
    val green: List<CurvePoint> = IDENTITY_CURVE_POINTS,
    val blue: List<CurvePoint> = IDENTITY_CURVE_POINTS
) {
    /** 读取指定通道的控制点 */
    fun points(channel: CurveChannel): List<CurvePoint> = when (channel) {
        CurveChannel.RGB -> master
        CurveChannel.RED -> red
        CurveChannel.GREEN -> green
        CurveChannel.BLUE -> blue
    }

    /** 替换指定通道的控制点（自动整理：排序、夹取、限制数量） */
    fun withPoints(channel: CurveChannel, points: List<CurvePoint>): ToneCurve {
        val cleaned = sanitize(points)
        return when (channel) {
            CurveChannel.RGB -> copy(master = cleaned)
            CurveChannel.RED -> copy(red = cleaned)
            CurveChannel.GREEN -> copy(green = cleaned)
            CurveChannel.BLUE -> copy(blue = cleaned)
        }
    }

    /** 把某通道恢复为恒等曲线 */
    fun reset(channel: CurveChannel): ToneCurve =
        withPoints(channel, IDENTITY_CURVE_POINTS)

    /** 是否四条曲线都是恒等（可直接跳过曲线阶段） */
    val isIdentity: Boolean
        get() = isIdentityPoints(master) && isIdentityPoints(red) &&
            isIdentityPoints(green) && isIdentityPoints(blue)

    val hasChannelCurves: Boolean
        get() = !isIdentityPoints(red) || !isIdentityPoints(green) || !isIdentityPoints(blue)

    companion object {
        const val MAX_POINTS = 8

        val IDENTITY = ToneCurve()

        /** 判断一组点是否等价于恒等曲线 */
        fun isIdentityPoints(points: List<CurvePoint>): Boolean {
            val cleaned = sanitize(points)
            return cleaned.size == 2 &&
                cleaned[0].x == 0f && cleaned[0].y == 0f &&
                cleaned[1].x == 1f && cleaned[1].y == 1f
        }

        /**
         * 整理控制点：按 x 排序、去重、首个 x 固定 0、末个 x 固定 1、y 夹到 0..1、
         * 最多保留 [MAX_POINTS] 个（超出时丢弃中间最接近的点）。
         */
        fun sanitize(points: List<CurvePoint>): List<CurvePoint> {
            if (points.isEmpty()) return IDENTITY_CURVE_POINTS
            val sorted = points
                .map { CurvePoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
                .sortedBy { it.x }
                .toMutableList()

            // 相同 x 只保留最后一个（拖拽重叠时不产生竖直段）
            var i = 1
            while (i < sorted.size) {
                if (sorted[i].x <= sorted[i - 1].x + 1e-4f) {
                    sorted.removeAt(i - 1)
                    if (i > 1) i--
                } else {
                    i++
                }
            }
            if (sorted.isEmpty()) return IDENTITY_CURVE_POINTS

            // 首尾固定 x = 0 / 1
            sorted[0] = sorted[0].copy(x = 0f)
            sorted[sorted.size - 1] = sorted[sorted.size - 1].copy(x = 1f)

            if (sorted.size == 1) {
                return listOf(CurvePoint(0f, sorted[0].y), CurvePoint(1f, sorted[0].y))
            }
            while (sorted.size > MAX_POINTS) {
                // 删除与相邻点距离最近的中间点
                var bestIndex = 1
                var bestCost = Float.MAX_VALUE
                for (k in 1 until sorted.size - 1) {
                    val cost = (sorted[k].x - sorted[k - 1].x) + (sorted[k + 1].x - sorted[k].x)
                    if (cost < bestCost) {
                        bestCost = cost
                        bestIndex = k
                    }
                }
                sorted.removeAt(bestIndex)
            }
            return sorted
        }
    }
}
