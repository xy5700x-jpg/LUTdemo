package com.example.lutdemo.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.adjust.ScopeMode
import com.example.lutdemo.core.adjust.ScopeMonitor

/**
 * 预览区叠加的专业监视工具：波形图 / 矢量示波器 / 过曝欠曝斑马纹。
 *
 * 统计由纯 Kotlin [ScopeMonitor] 完成（抽样步长 8，1440px 预览也只有约 3 万采样点），
 * 这里只负责绘制，因此不会拖慢防抖渲染，也不改动画面像素。
 */
@Composable
fun ScopeView(bitmap: Bitmap, mode: ScopeMode, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val data = remember(bitmap, mode) { analyze(bitmap, mode) }
    val clipping = data.clipping
    Box(
        modifier = modifier
            .size(168.dp, 120.dp)
            .semantics { contentDescription = "${mode.label}监视面板" },
        contentAlignment = Alignment.BottomStart
    ) {
        Canvas(modifier = Modifier.size(168.dp, 120.dp)) {
            drawRect(Color(0x99000000))
            val w = size.width
            val h = size.height
            when (mode) {
                ScopeMode.WAVEFORM -> {
                    val wave = data.waveform
                    if (wave != null) {
                        val max = wave.max.toFloat()
                        val cellW = w / wave.columns
                        val cellH = h / wave.rows
                        for (row in 0 until wave.rows) {
                            for (col in 0 until wave.columns) {
                                val i = row * wave.columns + col
                                val x = col * cellW
                                val y = row * cellH
                                listOf(
                                    wave.red[i] to Color(0xAAFF5252),
                                    wave.green[i] to Color(0xAA69F0AE),
                                    wave.blue[i] to Color(0xAA448AFF)
                                ).forEach { (value, color) ->
                                    if (value > 0) {
                                        val a = (value / max).coerceIn(0.08f, 1f)
                                        drawRect(color.copy(alpha = a * 0.85f), Offset(x, y), Size(cellW, cellH))
                                    }
                                }
                            }
                        }
                    }
                }
                ScopeMode.VECTORSCOPE -> {
                    val vec = data.vectorscope
                    if (vec != null) {
                        val max = vec.max.toFloat()
                        val cellW = w / vec.grid
                        val cellH = h / vec.grid
                        for (row in 0 until vec.grid) {
                            for (col in 0 until vec.grid) {
                                val value = vec.bins[row * vec.grid + col]
                                if (value > 0) {
                                    val a = (value / max).coerceIn(0.15f, 1f)
                                    drawRect(primary.copy(alpha = a), Offset(col * cellW, row * cellH), Size(cellW, cellH))
                                }
                            }
                        }
                        // 肤色线（I 轴，约 123°）
                        drawLine(Color(0xFFFFC400), Offset(w / 2f, h / 2f),
                            Offset(w * 0.78f, h * 0.14f), strokeWidth = 2f)
                        drawCircle(Color(0xFFFFFFFF), 3f, Offset(w / 2f, h / 2f))
                    }
                }
                ScopeMode.ZEBRA -> {
                    val grid = data.zebra
                    if (grid != null) {
                        val n = ScopeMonitor.GRID
                        val cellW = w / n
                        val cellH = h / n
                        for (row in 0 until n) {
                            for (col in 0 until n) {
                                if (grid[row * n + col]) {
                                    drawRect(Color(0x66FF5252), Offset(col * cellW, row * cellH), Size(cellW, cellH))
                                }
                            }
                        }
                    }
                }
                ScopeMode.OFF -> Unit
            }
        }
        Text(
            text = mode.label + if (clipping != null) " · 过曝 ${(clipping.overRatio * 100).toInt()}% / 欠曝 ${(clipping.underRatio * 100).toInt()}%" else "",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.align(Alignment.TopStart)
        )
    }
}

private class ScopeData(
    val waveform: ScopeMonitor.Waveform?,
    val vectorscope: ScopeMonitor.Vectorscope?,
    val zebra: BooleanArray?,
    val clipping: ScopeMonitor.Clipping?
)

private fun analyze(bitmap: Bitmap, mode: ScopeMode): ScopeData {
    if (bitmap.isRecycled || mode == ScopeMode.OFF) return ScopeData(null, null, null, null)
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return ScopeData(null, null, null, null)
    val pixels = IntArray(w * h)
    runCatching { bitmap.getPixels(pixels, 0, w, 0, 0, w, h) }
        .getOrNull() ?: return ScopeData(null, null, null, null)
    return ScopeData(
        waveform = if (mode == ScopeMode.WAVEFORM) ScopeMonitor.waveform(pixels, w, h, 8) else null,
        vectorscope = if (mode == ScopeMode.VECTORSCOPE) ScopeMonitor.vectorscope(pixels, pixels.size, 8) else null,
        zebra = if (mode == ScopeMode.ZEBRA) ScopeMonitor.zebra(pixels, w, h, 8) else null,
        clipping = ScopeMonitor.clipping(pixels, pixels.size, 16)
    )
}
