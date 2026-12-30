package com.example.lutdemo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.image.HistogramData

/**
 * RGB 直方图（右下角小窗 / 曲线编辑器背景共用）。
 *
 * 红绿蓝三条分布用加色混合叠在一起，白色细线表示亮度分布；
 * 画在深色半透明底上，任何画面上都清晰可见。
 */
@Composable
fun HistogramView(
    data: HistogramData?,
    modifier: Modifier = Modifier,
    showLuminance: Boolean = true
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB3000000))
    ) {
        val histogram = data ?: return@Canvas
        val max = histogram.max.coerceAtLeast(1).toFloat()
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        fun filledPath(bins: IntArray): Path {
            val path = Path()
            path.moveTo(0f, height)
            for (i in 0 until 256) {
                val x = i / 255f * width
                val y = height - (bins[i] / max).coerceIn(0f, 1f) * (height - 2f)
                path.lineTo(x, y)
            }
            path.lineTo(width, height)
            path.close()
            return path
        }

        drawPath(filledPath(histogram.red), Color(0xFFFF3B30), alpha = 0.55f, blendMode = BlendMode.Plus)
        drawPath(filledPath(histogram.green), Color(0xFF34C759), alpha = 0.55f, blendMode = BlendMode.Plus)
        drawPath(filledPath(histogram.blue), Color(0xFF0A84FF), alpha = 0.55f, blendMode = BlendMode.Plus)

        if (showLuminance) {
            val path = Path()
            for (i in 0 until 256) {
                val x = i / 255f * width
                val y = height - (histogram.luminance[i] / max).coerceIn(0f, 1f) * (height - 2f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.55f),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}
