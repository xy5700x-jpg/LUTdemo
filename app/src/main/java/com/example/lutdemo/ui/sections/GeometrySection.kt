package com.example.lutdemo.ui.sections

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.params.CropRect
import com.example.lutdemo.core.params.Geometry
import com.example.lutdemo.core.params.LensCorrection
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * 「裁剪」分页：交互式裁剪框（拖动四角 / 整体移动）+ 宽高比预设 +
 * 拉直（-45°..45°）+ 水平 / 垂直透视矫正 + 90° 旋转 / 翻转。
 */
@Composable
fun GeometrySection(state: EditorUiState, viewModel: EditorViewModel) {
    val geometry = state.params.geometry
    val source = state.sourcePreview ?: state.original
    val crop = geometry.crop ?: CropRect()

    SectionCard(title = "裁剪") {
        if (source == null) {
            Text(
                text = "选择图片后可拖动裁剪框",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            CropOverlay(
                bitmap = source,
                crop = crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(10.dp)),
                onChange = { rect -> viewModel.updateGeometry { it.copy(crop = rect) } }
            )
            val aspects = listOf(
                "自由" to null,
                "1:1" to 1f,
                "4:5" to 0.8f,
                "3:2" to 1.5f,
                "16:9" to 16f / 9f,
                "原图" to source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                aspects.forEach { (label, ratio) ->
                    TextButton(
                        onClick = {
                            val next = if (ratio == null) {
                                // 自由：保持当前框不动
                                crop
                            } else {
                                crop.withAspect(ratio, source.width, source.height)
                            }
                            viewModel.updateGeometry { it.copy(crop = next.takeIf { r -> !r.isFullFrame }) }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp)
                    ) { Text(label, style = MaterialTheme.typography.labelMedium) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    text = "裁剪比例 ${"%.0f".format((crop.right - crop.left) * source.width)}×" +
                        "${"%.0f".format((crop.bottom - crop.top) * source.height)} px（占原图比例）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (!crop.isFullFrame || crop.left > 0f || crop.top > 0f) {
                    TextButton(onClick = { viewModel.updateGeometry { it.copy(crop = null) } }) { Text("还原裁剪") }
                }
            }
        }
    }

    SectionCard(title = "拉直") {
        OutlinedButton(onClick = viewModel::autoStraighten, modifier = Modifier.fillMaxWidth()) {
            Text("自动拉直（检测画面倾斜）")
        }
        AdjustSlider(
            label = "旋转角度",
            value = geometry.straighten,
            valueRange = -45f..45f,
            valueText = String.format(java.util.Locale.US, "%+.1f°", geometry.straighten),
            onChange = { value -> viewModel.updateGeometry { it.copy(straighten = value) } }
        )
        if (geometry.straighten != 0f) {
            TextButton(onClick = { viewModel.updateGeometry { it.copy(straighten = 0f) } }) { Text("角度归零") }
        }
        Text(
            text = "拉直会自动放大画面填满画幅，不会露出黑角；预览与导出使用同一套变换。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(title = "透视矫正") {
        AdjustSlider(
            label = "垂直透视（顶部收窄）",
            value = geometry.perspectiveV,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateGeometry { it.copy(perspectiveV = value) } }
        )
        AdjustSlider(
            label = "水平透视（左侧收窄）",
            value = geometry.perspectiveH,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateGeometry { it.copy(perspectiveH = value) } }
        )
        if (geometry.perspectiveV != 0f || geometry.perspectiveH != 0f) {
            TextButton(onClick = { viewModel.updateGeometry { it.copy(perspectiveV = 0f, perspectiveH = 0f) } }) {
                Text("透视归零")
            }
        }
        Text(
            text = "适合矫正拍建筑时的仰拍汇聚线：先拉直水平，再用透视把竖直边拉回平行。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(title = "镜头校正（手动）") {
        val lens = state.params.lens
        AdjustSlider(
            label = "畸变（正 = 校正桶形，负 = 校正枕形）",
            value = lens.distortion,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateLens { it.copy(distortion = value) } }
        )
        AdjustSlider(
            label = "暗角补偿（正 = 提亮四角，负 = 压暗四角）",
            value = lens.vignette,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateLens { it.copy(vignette = value) } }
        )
        AdjustSlider(
            label = "色散（消除红蓝色边）",
            value = lens.chromatic,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateLens { it.copy(chromatic = value) } }
        )
        if (!lens.isNeutral) {
            TextButton(onClick = { viewModel.updateLens { LensCorrection() } }) { Text("镜头校正归零") }
        }
        Text(
            text = "纯径向模型 + 双线性重采样：畸变会自动缩放避免露黑角，暗角补偿只改四角亮度，色散分别缩放红 / 蓝通道。" +
                "适合广角端去桶形、去暗角与去紫边；预览与全尺寸导出使用同一套变换。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(title = "旋转与翻转") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.rotateCounterClockwise() } },
                modifier = Modifier.weight(1f)
            ) { Text("左转 90°") }
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.rotateClockwise() } },
                modifier = Modifier.weight(1f)
            ) { Text("右转 90°") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.toggleFlipHorizontal() } },
                modifier = Modifier.weight(1f)
            ) { Text(if (geometry.flipHorizontal) "取消水平翻转" else "水平翻转") }
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.toggleFlipVertical() } },
                modifier = Modifier.weight(1f)
            ) { Text(if (geometry.flipVertical) "取消垂直翻转" else "垂直翻转") }
        }
        if (!geometry.isIdentity) {
            Text(
                text = "当前：旋转 ${geometry.rotation}°" +
                    (if (geometry.flipHorizontal) " · 水平翻转" else "") +
                    (if (geometry.flipVertical) " · 垂直翻转" else "") +
                    (if (crop.isFullFrame) "" else " · 已裁剪") +
                    (if (geometry.straighten != 0f) " · 拉直 %.1f°".format(geometry.straighten) else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(onClick = { viewModel.updateGeometry { Geometry() } }) { Text("复位全部几何") }
        }
        Text(
            text = "裁剪 / 拉直 / 透视 / 旋转全部是非破坏性的：只在预览和导出时应用，原图不会被修改；修复笔与局部蒙版的位置基于源图坐标，裁剪后依然对齐。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 交互式裁剪框：底图按 ContentScale.Fit 绘制，上层 Canvas 画遮罩与手柄。
 * 手指按住四角手柄拖动改框，按住框内拖动整体移动。
 */
@Composable
private fun CropOverlay(
    bitmap: Bitmap,
    crop: CropRect,
    modifier: Modifier = Modifier,
    onChange: (CropRect) -> Unit
) {
    val currentBitmap by rememberUpdatedState(bitmap)
    val currentCrop by rememberUpdatedState(crop)
    val currentOnChange by rememberUpdatedState(onChange)

    Box(modifier = modifier) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "裁剪预览",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val viewW = size.width.toFloat()
                        val viewH = size.height.toFloat()
                        if (viewW <= 0f || viewH <= 0f) return@awaitEachGesture
                        val bmp = currentBitmap
                        val frame = imageFrame(viewW, viewH, bmp.width, bmp.height)

                        val startCrop = currentCrop.sanitized()
                        val px = listOf(
                            Offset(frame.left + startCrop.left * frame.width, frame.top + startCrop.top * frame.height),
                            Offset(frame.left + startCrop.right * frame.width, frame.top + startCrop.top * frame.height),
                            Offset(frame.left + startCrop.right * frame.width, frame.top + startCrop.bottom * frame.height),
                            Offset(frame.left + startCrop.left * frame.width, frame.top + startCrop.bottom * frame.height)
                        )
                        val touchRadius = 36f
                        val handle = px.indexOfFirst { hypot(down.position.x - it.x, down.position.y - it.y) <= touchRadius }
                        val mode = when {
                            handle >= 0 -> handle
                            down.position.x in px[0].x..px[2].x && down.position.y in px[0].y..px[2].y -> 4
                            else -> -1
                        }
                        if (mode < 0) return@awaitEachGesture

                        val startPos = down.position
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if (!change.pressed) break
                            val dx = (change.position.x - startPos.x) / frame.width
                            val dy = (change.position.y - startPos.y) / frame.height
                            val minSize = 0.04f
                            var l = startCrop.left
                            var t = startCrop.top
                            var r = startCrop.right
                            var b = startCrop.bottom
                            when (mode) {
                                0 -> {
                                    l = (startCrop.left + dx).coerceIn(0f, r - minSize)
                                    t = (startCrop.top + dy).coerceIn(0f, b - minSize)
                                }
                                1 -> {
                                    r = (startCrop.right + dx).coerceIn(l + minSize, 1f)
                                    t = (startCrop.top + dy).coerceIn(0f, b - minSize)
                                }
                                2 -> {
                                    r = (startCrop.right + dx).coerceIn(l + minSize, 1f)
                                    b = (startCrop.bottom + dy).coerceIn(t + minSize, 1f)
                                }
                                3 -> {
                                    l = (startCrop.left + dx).coerceIn(0f, r - minSize)
                                    b = (startCrop.bottom + dy).coerceIn(t + minSize, 1f)
                                }
                                else -> {
                                    // 整体移动：保持宽高，限制在图内
                                    val w = startCrop.right - startCrop.left
                                    val h = startCrop.bottom - startCrop.top
                                    l = (startCrop.left + dx).coerceIn(0f, 1f - w)
                                    t = (startCrop.top + dy).coerceIn(0f, 1f - h)
                                    r = l + w
                                    b = t + h
                                }
                            }
                            val next = CropRect(l, t, r, b).sanitized()
                            currentOnChange(next)
                            change.consume()
                        }
                    }
                }
        ) {
            val bmp = currentBitmap
            val frame = imageFrame(size.width, size.height, bmp.width, bmp.height)
            val c = currentCrop.sanitized()
            val rect = Rect(
                left = frame.left + c.left * frame.width,
                top = frame.top + c.top * frame.height,
                right = frame.left + c.right * frame.width,
                bottom = frame.top + c.bottom * frame.height
            )
            // 裁剪框外遮罩（四条矩形拼起来）
            val dim = Color.Black.copy(alpha = 0.55f)
            drawRect(dim, Offset(0f, 0f), Size(size.width, rect.top.coerceAtLeast(0f)))
            drawRect(dim, Offset(0f, rect.bottom), Size(size.width, (size.height - rect.bottom).coerceAtLeast(0f)))
            drawRect(dim, Offset(0f, rect.top), Size(rect.left.coerceAtLeast(0f), rect.height))
            drawRect(dim, Offset(rect.right, rect.top), Size((size.width - rect.right).coerceAtLeast(0f), rect.height))
            // 边框
            drawRect(
                color = Color.White,
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = 2f)
            )
            // 三分线
            val gridColor = Color.White.copy(alpha = 0.45f)
            for (i in 1..2) {
                val x = rect.left + rect.width * i / 3f
                val y = rect.top + rect.height * i / 3f
                drawLine(gridColor, Offset(x, rect.top), Offset(x, rect.bottom), strokeWidth = 1f)
                drawLine(gridColor, Offset(rect.left, y), Offset(rect.right, y), strokeWidth = 1f)
            }
            // 四角手柄
            val corners = listOf(rect.topLeft, rect.topRight, rect.bottomRight, rect.bottomLeft)
            corners.forEach { corner ->
                drawCircle(Color.White, radius = 7f, center = corner)
                drawCircle(Color(0xFF1F6FEB), radius = 5f, center = corner)
            }
        }
    }
}

/** Fit 模式下图片在视图中的实际绘制矩形 */
private fun imageFrame(viewW: Float, viewH: Float, bmpW: Int, bmpH: Int): Rect {
    if (viewW <= 0f || viewH <= 0f || bmpW <= 0 || bmpH <= 0) return Rect.Zero
    val scale = min(viewW / bmpW, viewH / bmpH)
    val drawW = bmpW * scale
    val drawH = bmpH * scale
    val left = (viewW - drawW) / 2f
    val top = (viewH - drawH) / 2f
    return Rect(left, top, left + drawW, top + drawH)
}
