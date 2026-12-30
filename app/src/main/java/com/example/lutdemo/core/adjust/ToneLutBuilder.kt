package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.ToneCurve
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * 逐通道色调映射 LUT 生成器。
 *
 * 把「只跟单通道取值有关」的处理全部烘焙成 3 张 256 级查找表：
 * 白平衡 → 曝光 → 高光 / 阴影 / 白色 / 黑色 → 对比度 → 亮度 → 总曲线 → 单通道曲线。
 *
 * 好处：
 * - 逐像素只需三次数组查表，滑块实时预览几乎无开销，24MP 导出也很快；
 * - 与「大图分条处理」天然兼容，不需要跨条带的中间状态；
 * - 所有运算都是纯 Kotlin，方便在 JVM 单元测试里验证。
 */
object ToneLutBuilder {

    /** 三个通道的 256 级查找表，值为 0..255 */
    class ChannelLuts(
        val r: IntArray,
        val g: IntArray,
        val b: IntArray
    )

    /** 根据参数生成三通道 LUT；当色调参数全为中性且没有曲线时返回恒等表 */
    fun build(params: EditParams): ChannelLuts {
        val adj = params.adjustments
        val master = if (ToneCurve.isIdentityPoints(params.toneCurve.master)) null
        else CurveMath.table(params.toneCurve.master)
        val redCurve = if (ToneCurve.isIdentityPoints(params.toneCurve.red)) null
        else CurveMath.table(params.toneCurve.red)
        val greenCurve = if (ToneCurve.isIdentityPoints(params.toneCurve.green)) null
        else CurveMath.table(params.toneCurve.green)
        val blueCurve = if (ToneCurve.isIdentityPoints(params.toneCurve.blue)) null
        else CurveMath.table(params.toneCurve.blue)

        return ChannelLuts(
            r = buildChannel(0, adj, master, redCurve),
            g = buildChannel(1, adj, master, greenCurve),
            b = buildChannel(2, adj, master, blueCurve)
        )
    }

    /** 白平衡在某个通道上的归一化偏移（0..1 空间，±30/255） */
    fun whiteBalanceOffset(channel: Int, adj: Adjustments): Float {
        val temp = adj.temperature / 100f * (30f / 255f)
        val tint = adj.tint / 100f * (30f / 255f)
        return when (channel) {
            0 -> temp + tint * 0.5f
            1 -> -tint
            else -> -temp + tint * 0.5f
        }
    }

    private fun buildChannel(
        channel: Int,
        adj: Adjustments,
        master: FloatArray?,
        channelCurve: FloatArray?
    ): IntArray {
        val out = IntArray(256)
        val wb = whiteBalanceOffset(channel, adj)
        // 曝光：±100 映射到 ±2 EV
        val exposureGain = 2f.pow(adj.exposure / 100f * 2f)
        val contrast = 1f + adj.contrast / 100f
        val brightnessOffset = adj.brightness / 100f * (80f / 255f)
        val highlights = adj.highlights / 100f
        val shadows = adj.shadows / 100f
        val whites = adj.whites / 100f
        val blacks = adj.blacks / 100f

        for (i in 0..255) {
            var x = i / 255f
            // 1) 白平衡
            x = (x + wb).coerceIn(0f, 1f)
            // 2) 曝光
            x = (x * exposureGain).coerceIn(0f, 1f)
            // 3) 影调范围：高光 / 阴影 / 白色 / 黑色
            // 权重用「钟形」：两端为 0（纯黑 / 纯白锚定不动），中间平滑过渡
            if (highlights != 0f) {
                x = applyRange(x, highlights, bell(x, 0.45f, 1f), upScale = 0.55f, downScale = 0.30f)
            }
            if (shadows != 0f) {
                x = applyRange(x, shadows, bell(x, 0f, 0.6f), upScale = 0.60f, downScale = 0.60f)
            }
            if (whites != 0f) {
                x = applyRange(x, whites, smoothStep(0.55f, 1f, x), upScale = 0.50f, downScale = 0.25f)
            }
            if (blacks != 0f) {
                x = applyRange(x, blacks, bell(x, 0f, 0.45f), upScale = 0.55f, downScale = 0.60f)
            }
            // 4) 对比度（围绕 0.5 中灰缩放）
            if (contrast != 1f) {
                x = (x - 0.5f) * contrast + 0.5f
            }
            // 5) 亮度（加性偏移，兼容旧版）
            if (brightnessOffset != 0f) {
                x += brightnessOffset
            }
            x = x.coerceIn(0f, 1f)
            // 6) 曲线：先总曲线，再单通道曲线
            if (master != null) x = CurveMath.sample(master, x)
            if (channelCurve != null) x = CurveMath.sample(channelCurve, x)
            var value = (x.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            // 保证 LUT 单调不减：极端参数叠加时也不会出现亮度倒挂（反而观感更自然）
            if (i > 0 && value < out[i - 1]) value = out[i - 1]
            out[i] = value
        }
        return out
    }

    /** 钟形权重：x 在 [start, end] 内为 sin(πt)，两端为 0、中点附近为 1 */
    private fun bell(x: Float, start: Float, end: Float): Float {
        val t = ((x - start) / (end - start)).coerceIn(0f, 1f)
        if (t <= 0f || t >= 1f) return 0f
        return sin(PI.toFloat() * t)
    }

    /**
     * 在指定权重区域抬升或压暗：
     * amount > 0 向白端推进，amount < 0 向黑端推进；
     * 权重越小（离该区域越远）影响越弱，保证过渡平滑。
     */
    private fun applyRange(x: Float, amount: Float, weight: Float, upScale: Float, downScale: Float): Float {
        if (amount == 0f || weight <= 0f) return x
        return if (amount > 0f) {
            x + amount * weight * (1f - x) * upScale
        } else {
            x + amount * weight * x * downScale
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
