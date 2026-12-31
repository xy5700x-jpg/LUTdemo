package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.BrushStamp
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 局部蒙版权重计算（纯函数，方便单元测试）。
 *
 * 所有坐标用像素坐标 (x, y) + 图像尺寸 (width, height)，权重归一化到 0f..1f。
 * 预览图与导出原图分辨率不同，但归一化坐标一致，因此权重形状完全成比例。
 */
object MaskMath {

    /** 计算蒙版在像素 (x, y) 处的权重 0f..1f */
    fun weight(mask: LocalMask, x: Int, y: Int, width: Int, height: Int): Float {
        if (width <= 0 || height <= 0) return 0f
        val u = (x + 0.5f) / width
        val v = (y + 0.5f) / height
        var w = when (mask.type) {
            MaskType.LINEAR -> linearWeight(mask, u, v)
            MaskType.RADIAL -> radialWeight(mask, u, v)
            MaskType.BRUSH -> brushWeight(mask.stamps, x, y, width, height)
        }
        // 画笔擦除：从已画出的区域里减去擦除笔触
        if (mask.type == MaskType.BRUSH && mask.eraseStamps.isNotEmpty()) {
            w = (w - brushWeight(mask.eraseStamps, x, y, width, height)).coerceAtLeast(0f)
        }
        return (w * mask.density.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }

    /** 归一化坐标处的权重（UI 预览用） */
    fun weightAt(mask: LocalMask, u: Float, v: Float, width: Int = 1000, height: Int = 1000): Float =
        weight(mask, (u * width).toInt().coerceIn(0, width - 1), (v * height).toInt().coerceIn(0, height - 1), width, height)

    /**
     * 线性渐变：沿角度方向投影，位置 [LocalMask.position] 之前为满强度，
     * 之后过渡到 0，过渡带宽度由 feather 决定。
     */
    private fun linearWeight(mask: LocalMask, u: Float, v: Float): Float {
        val rad = mask.angle * PI.toFloat() / 180f
        val proj = (u - 0.5f) * cos(rad) + (v - 0.5f) * sin(rad) + 0.5f
        val feather = mask.feather.coerceIn(0.01f, 1f)
        val half = feather * 0.5f
        val center = mask.position.coerceIn(0f, 1f)
        return 1f - smoothStep(center - half, center + half, proj)
    }

    /** 径向（椭圆）蒙版：半径内为 1，按 feather 向外羽化；可反向 */
    private fun radialWeight(mask: LocalMask, u: Float, v: Float): Float {
        val ru = mask.radiusU.coerceAtLeast(0.01f)
        val rv = mask.radiusV.coerceAtLeast(0.01f)
        val dx = (u - mask.centerU) / ru
        val dy = (v - mask.centerV) / rv
        val d = sqrt(dx * dx + dy * dy)
        val feather = mask.feather.coerceIn(0.01f, 1f)
        val w = 1f - smoothStep(1f - feather, 1f, d)
        return if (mask.invert) 1f - w else w
    }

    /** 画笔：多个圆形笔触取最大权重，边缘平滑衰减 */
    private fun brushWeight(stamps: List<BrushStamp>, x: Int, y: Int, width: Int, height: Int): Float {
        var best = 0f
        val shortSide = min(width, height).toFloat()
        for (stamp in stamps) {
            val cx = stamp.u * width
            val cy = stamp.v * height
            val radiusPx = max(1f, stamp.radius * shortSide)
            val dx = x + 0.5f - cx
            val dy = y + 0.5f - cy
            val d = sqrt(dx * dx + dy * dy) / radiusPx
            if (d >= 1f) continue
            // 硬度以内满强度，之后平滑衰减到 0（默认 0.55 与旧版一致）
            val hard = stamp.hardness.coerceIn(0.05f, 0.98f)
            val w = (1f - smoothStep(hard, 1f, d)) * stamp.strength.coerceIn(0f, 1f)
            if (w > best) best = w
        }
        return best
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
