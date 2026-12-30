package com.example.lutdemo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.adjust.CurveMath
import com.example.lutdemo.core.image.HistogramData
import com.example.lutdemo.core.params.CurveChannel
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.ToneCurve

/**
 * 色调曲线编辑器：拖动控制点调曲线，点空白处添加控制点。
 *
 * - 通道切换：RGB 总曲线 / 红 / 绿 / 蓝
 * - 背景显示亮度直方图作参考，方便判断高光、阴影的分布
 * - 首尾控制点的 x 固定在 0 / 1（只可上下拖），内部点不会越过相邻点
 * - 最多 8 个控制点，超过后不再添加
 */
@Composable
fun CurveEditor(
    curve: ToneCurve,
    histogram: HistogramData?,
    onChange: (CurveChannel, List<CurvePoint>) -> Unit,
    onReset: (CurveChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    var channel by remember { mutableStateOf(CurveChannel.RGB) }
    val points = curve.points(channel)

    val currentPoints by rememberUpdatedState(points)
    val currentChannel by rememberUpdatedState(channel)
    val currentOnChange by rememberUpdatedState(onChange)

    val gridColor = Color(0x33FFFFFF)
    val diagonalColor = Color(0x40FFFFFF)
    val curveColor = when (channel) {
        CurveChannel.RGB -> Color(0xFFE8EEF6)
        CurveChannel.RED -> Color(0xFFFF7B72)
        CurveChannel.GREEN -> Color(0xFF6BD68A)
        CurveChannel.BLUE -> Color(0xFF64A8FF)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChipSelector(
                options = CurveChannel.entries.map { it to it.label },
                selected = channel,
                onSelect = { channel = it },
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onReset(channel) }) { Text("重置") }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101418))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        val height = size.height.toFloat()
                        if (width <= 0f || height <= 0f) return@awaitEachGesture

                        val working = currentPoints.toMutableList()
                        val nx = (down.position.x / width).coerceIn(0f, 1f)
                        val ny = (1f - down.position.y / height).coerceIn(0f, 1f)

                        // 命中最近的控制点（归一化距离 < 0.09 视为命中）
                        var index = -1
                        var bestDist = Float.MAX_VALUE
                        for (i in working.indices) {
                            val dx = working[i].x - nx
                            val dy = working[i].y - ny
                            val dist = dx * dx + dy * dy
                            if (dist < bestDist) {
                                bestDist = dist
                                index = i
                            }
                        }
                        if (index == -1 || bestDist > 0.09f * 0.09f) {
                            // 空白处按下：添加控制点（受上限约束）
                            index = if (working.size < ToneCurve.MAX_POINTS) {
                                working.add(CurvePoint(nx, ny))
                                val sorted = ToneCurve.sanitize(working)
                                working.clear()
                                working.addAll(sorted)
                                working.indexOfFirst { it.x == nx && it.y == ny }
                            } else {
                                -1
                            }
                            if (index >= 0) currentOnChange.invoke(currentChannel, working.toList())
                        }
                        if (index < 0) return@awaitEachGesture

                        val isFirst = index == 0
                        val isLast = index == working.size - 1

                        drag(down.id) { change ->
                            val pos = change.position
                            val rawX = (pos.x / width).coerceIn(0f, 1f)
                            val y = (1f - pos.y / height).coerceIn(0f, 1f)
                            val x = when {
                                isFirst -> 0f
                                isLast -> 1f
                                else -> {
                                    val minX = working[index - 1].x + 0.02f
                                    val maxX = working[index + 1].x - 0.02f
                                    if (minX <= maxX) rawX.coerceIn(minX, maxX) else rawX
                                }
                            }
                            working[index] = CurvePoint(x, y)
                            currentOnChange.invoke(currentChannel, working.toList())
                            change.consume()
                        }
                    }
                }
        ) {
            val width = size.width
            val height = size.height

            // 直方图背景（亮度）
            val data = histogram
            if (data != null) {
                val max = data.max.coerceAtLeast(1).toFloat()
                val path = Path()
                path.moveTo(0f, height)
                for (i in 0 until 256) {
                    val x = i / 255f * width
                    val y = height - (data.luminance[i] / max).coerceIn(0f, 1f) * height
                    path.lineTo(x, y)
                }
                path.lineTo(width, height)
                path.close()
                drawPath(path, Color.White.copy(alpha = 0.14f))
            }

            // 网格
            for (i in 1..3) {
                val x = width * i / 4f
                val y = height * i / 4f
                drawLine(gridColor, Offset(x, 0f), Offset(x, height), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, y), Offset(width, y), strokeWidth = 1f)
            }
            // 外框
            drawRect(color = Color(0x22FFFFFF), style = Stroke(width = 1f))
            // 对角参考线（恒等曲线）
            drawLine(diagonalColor, Offset(0f, height), Offset(width, 0f), strokeWidth = 1f)

            // 曲线
            val table = CurveMath.table(points)
            val path = Path()
            path.moveTo(0f, height - table[0].coerceIn(0f, 1f) * height)
            for (i in 1 until 256) {
                val x = i / 255f * width
                val y = height - table[i].coerceIn(0f, 1f) * height
                path.lineTo(x, y)
            }
            drawPath(path, curveColor, style = Stroke(width = 2.dp.toPx()))

            // 控制点
            val radius = 4.5.dp.toPx()
            points.forEach { point ->
                val center = Offset(point.x * width, (1f - point.y) * height)
                drawCircle(Color(0xFF101418), radius = radius + 1.5f, center = center)
                drawCircle(curveColor, radius = radius, center = center)
            }
        }

        Text(
            text = "拖动圆点调整曲线，点空白处添加控制点（最多 ${ToneCurve.MAX_POINTS} 个）；" +
                "向上提亮、向下压暗",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
