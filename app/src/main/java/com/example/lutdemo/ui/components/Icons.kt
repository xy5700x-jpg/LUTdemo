package com.example.lutdemo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.lutdemo.ui.theme.Ld

/** 图标种类：全部用 Canvas 手绘，避免额外引入 material-icons 依赖 */
enum class LdIconKind { BACK, EXPORT, COMPARE, SPARKLE, IMAGE, CHECK }

/**
 * 线性图标（24×24 视口等比缩放）。
 *
 * 用 Canvas 直接画路径而不是塞图片资源：体积小、任意尺寸清晰、颜色跟随主题。
 */
@Composable
fun LdIcon(
    kind: LdIconKind,
    size: Dp = 18.dp,
    color: Color = Ld.Txt,
    stroke: Dp = 2.dp
) {
    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val sw = stroke.toPx()
        val cap = StrokeCap.Round
        when (kind) {
            LdIconKind.BACK -> {
                drawLine(color, Offset(15f * u, 5f * u), Offset(8f * u, 12f * u), sw, cap)
                drawLine(color, Offset(8f * u, 12f * u), Offset(15f * u, 19f * u), sw, cap)
            }

            LdIconKind.EXPORT -> {
                drawLine(color, Offset(12f * u, 15.5f * u), Offset(12f * u, 3.5f * u), sw, cap)
                drawLine(color, Offset(7.5f * u, 8f * u), Offset(12f * u, 3.5f * u), sw, cap)
                drawLine(color, Offset(16.5f * u, 8f * u), Offset(12f * u, 3.5f * u), sw, cap)
                val tray = Path().apply {
                    moveTo(4.5f * u, 14f * u)
                    lineTo(4.5f * u, 18f * u)
                    lineTo(4.5f * u, 20.5f * u)
                    lineTo(19.5f * u, 20.5f * u)
                    lineTo(19.5f * u, 18f * u)
                    lineTo(19.5f * u, 14f * u)
                }
                drawPath(tray, color, style = Stroke(sw, cap = cap))
            }

            LdIconKind.COMPARE -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(3.5f * u, 6.5f * u),
                    size = Size(17f * u, 11f * u),
                    cornerRadius = CornerRadius(3f * u, 3f * u),
                    style = Stroke(sw)
                )
                drawLine(color, Offset(12f * u, 7f * u), Offset(12f * u, 17f * u), sw, cap)
            }

            LdIconKind.SPARKLE -> {
                val star = Path().apply {
                    moveTo(12f * u, 2.5f * u)
                    lineTo(14.2f * u, 9.8f * u)
                    lineTo(21.5f * u, 12f * u)
                    lineTo(14.2f * u, 14.2f * u)
                    lineTo(12f * u, 21.5f * u)
                    lineTo(9.8f * u, 14.2f * u)
                    lineTo(2.5f * u, 12f * u)
                    lineTo(9.8f * u, 9.8f * u)
                    close()
                }
                drawPath(star, color)
            }

            LdIconKind.IMAGE -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(3f * u, 3f * u),
                    size = Size(18f * u, 18f * u),
                    cornerRadius = CornerRadius(4f * u, 4f * u),
                    style = Stroke(sw)
                )
                drawCircle(color, radius = 1.7f * u, center = Offset(8.6f * u, 8.6f * u))
                val mountain = Path().apply {
                    moveTo(3.6f * u, 16.8f * u)
                    lineTo(8.3f * u, 12.1f * u)
                    lineTo(10.6f * u, 14.4f * u)
                    lineTo(12.7f * u, 12.3f * u)
                    lineTo(20.4f * u, 16.8f * u)
                }
                drawPath(mountain, color, style = Stroke(sw, cap = cap))
            }

            LdIconKind.CHECK -> {
                drawLine(color, Offset(5f * u, 12.5f * u), Offset(10f * u, 17.5f * u), sw, cap)
                drawLine(color, Offset(10f * u, 17.5f * u), Offset(19f * u, 7f * u), sw, cap)
            }
        }
    }
}
