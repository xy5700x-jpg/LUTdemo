package com.example.lutdemo.core.lut

import com.example.lutdemo.core.adjust.FloatColorPipeline
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.FilmEffects
import java.util.Locale
import kotlin.math.min

/**
 * 把当前调色配方导出成标准 3D LUT（.cube），可以拿去剪映 / 达芬奇 / Photoshop / 其它支持
 * .cube 的软件里复用同一套风格。
 *
 * 导出内容 = 「颜色相关的全部步骤」：3D LUT → 色调映射（白平衡 / 曝光 / 影调 / 曲线）→
 * 混色 / 色彩分级。空间类效果（颗粒、漏光、暗角、局部蒙版、细节、叠加）和构图 / 水印无法用
 * 3D LUT 表达，导出时自动忽略。
 *
 * 输出顺序与 `.cube` 规范一致：红色变化最快，其次绿色，最后蓝色。
 */
object CubeExporter {

    const val DEFAULT_SIZE = 33

    /**
     * 生成 .cube 文本。
     *
     * @param params 当前编辑参数
     * @param lut    当前引用的 3D LUT（可为 null）
     * @param title  标题（写进 TITLE 行）
     * @param size   LUT 格数 17 / 33 / 65
     */
    fun export(
        params: EditParams,
        lut: CubeLut?,
        title: String = "LUTdemo",
        size: Int = DEFAULT_SIZE
    ): String {
        val n = size.coerceIn(2, 65)
        // 只保留能写进 3D LUT 的颜色参数：空间类全部置为中性
        val colorOnly = params.copy(
            adjustments = params.adjustments.copy(grain = 0f, vignette = 0f),
            film = FilmEffects(),
            detail = com.example.lutdemo.core.params.DetailAdjustments(),
            localMasks = emptyList(),
            overlay = com.example.lutdemo.core.params.OverlayConfig(),
            watermark = com.example.lutdemo.core.watermark.WatermarkConfig(),
            frame = com.example.lutdemo.core.params.FrameConfig(enabled = false),
            healSpots = emptyList(),
            lens = com.example.lutdemo.core.params.LensCorrection()
        )
        val prepared = FloatColorPipeline.prepare(colorOnly, if (params.lutStrength > 0f) lut else null)
        val last = (n - 1).toFloat()
        val sb = StringBuilder(64 * n * n * n + 128)
        val safeTitle = title.replace(Regex("[\\r\\n\"]"), " ").trim().ifEmpty { "LUTdemo" }
        sb.append("TITLE \"").append(safeTitle).append("\"\n")
        sb.append("LUT_3D_SIZE ").append(n).append('\n')
        sb.append("DOMAIN_MIN 0.0 0.0 0.0\n")
        sb.append("DOMAIN_MAX 1.0 1.0 1.0\n")
        for (b in 0 until n) {
            val bf = b / last
            for (g in 0 until n) {
                val gf = g / last
                for (r in 0 until n) {
                    val rf = r / last
                    val out = if (prepared == null) {
                        floatArrayOf(rf, gf, bf)
                    } else {
                        FloatColorPipeline.mapColor(prepared, rf, gf, bf)
                    }
                    sb.append(String.format(Locale.US, "%.6f %.6f %.6f", out[0], out[1], out[2])).append('\n')
                }
            }
        }
        return sb.toString()
    }

    /** 粗略估算文本对应的格数（用于消息提示） */
    fun lineCount(cubeText: String): Int = min(0, cubeText.count { it == '\n' })
}
