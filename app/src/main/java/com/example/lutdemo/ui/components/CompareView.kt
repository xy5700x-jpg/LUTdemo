package com.example.lutdemo.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.image.HistogramData
import kotlin.math.abs
import kotlin.math.min

/** 预览模式 */
enum class CompareMode {
    /** 左右分屏，拖动分割线对比 */
    SPLIT,

    /** 只看原图 */
    ORIGINAL,

    /** 只看效果图 */
    PROCESSED
}

/**
 * 原图 / 效果图对比视图。
 *
 * SPLIT 模式下：底层画效果图，上层画原图并用 clipRect 裁掉右侧，
 * 两张图使用同一个 ContentScale.Fit，所以分割线两侧像素是一一对应的。
 *
 * 交互：
 * - 点按 / 横向拖动：移动分割线
 * - 长按：临时显示原图，松手恢复（Lightroom / Snapseed 的经典手势）
 * - [pickMode] 开启时：点按画面不做分割，而是把归一化坐标回调给 [onPickColor]（白平衡吸管）
 * - [showHistogram]：右上角叠加直方图小窗
 *
 * @param fraction 左侧显示原图的比例 0f..1f（由内部维护，可通过 [onFractionChange] 联动外部）
 */
@Composable
fun CompareView(
    original: Bitmap,
    processed: Bitmap,
    mode: CompareMode,
    modifier: Modifier = Modifier,
    fraction: Float = 0.5f,
    onFractionChange: (Float) -> Unit = {},
    showHistogram: Boolean = false,
    histogram: HistogramData? = null,
    pickMode: Boolean = false,
    onPickColor: ((Float, Float) -> Unit)? = null
) {
    var splitFraction by remember { mutableFloatStateOf(fraction) }
    var holdingOriginal by remember { mutableStateOf(false) }

    fun updateFraction(value: Float) {
        splitFraction = value.coerceIn(0f, 1f)
        onFractionChange(splitFraction)
    }

    // 手势协程里要读到最新值，用 rememberUpdatedState 避免重启 pointerInput
    val currentOriginal by rememberUpdatedState(original)
    val currentPickMode by rememberUpdatedState(pickMode)
    val currentOnPickColor by rememberUpdatedState(onPickColor)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0E1115))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()
                    if (width <= 0f || height <= 0f) return@awaitEachGesture

                    if (currentPickMode) {
                        // 吸管模式：等手指抬起再取点
                        var upPosition: Offset? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                upPosition = change.position
                                break
                            }
                        }
                        upPosition?.let { pos ->
                            val bitmap = currentOriginal
                            val uv = mapToImage(pos.x, pos.y, width, height, bitmap.width, bitmap.height)
                            if (uv != null) currentOnPickColor?.invoke(uv.first, uv.second)
                        }
                    } else {
                        // 非吸管模式：短按 / 横向拖动移动分割线；长按临时看原图
                        var longPressed = false
                        var dragging = false
                        val startX = down.position.x
                        val downTime = down.uptimeMillis
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // 父级（页面滚动）接管手势后退出：不消费事件，避免抢走竖向滚动
                            if (change.isConsumed) break
                            if (!change.pressed) {
                                if (!longPressed && !dragging) {
                                    updateFraction(change.position.x / width)
                                }
                                break
                            }
                            val dx = abs(change.position.x - startX)
                            if (!longPressed && !dragging && dx > viewConfiguration.touchSlop) {
                                dragging = true
                            }
                            if (!longPressed && !dragging &&
                                change.uptimeMillis - downTime >= viewConfiguration.longPressTimeoutMillis
                            ) {
                                longPressed = true
                                holdingOriginal = true
                            }
                            if (dragging && !longPressed) {
                                updateFraction(change.position.x / width)
                            }
                        }
                        holdingOriginal = false
                    }
                }
            }
            .clipToBounds()
    ) {
        val showProcessed = !holdingOriginal && mode != CompareMode.ORIGINAL
        val showOriginal = holdingOriginal || mode != CompareMode.PROCESSED
        val clipOriginal = mode == CompareMode.SPLIT && !holdingOriginal

        // 效果图始终铺满（作为底层）
        if (showProcessed) {
            Image(
                bitmap = processed.asImageBitmap(),
                contentDescription = "处理后的预览",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
        // 原图：分屏时只画左侧部分；长按或「原图」模式时整张画
        if (showOriginal) {
            Image(
                bitmap = original.asImageBitmap(),
                contentDescription = "原图预览",
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (clipOriginal) {
                            Modifier.drawWithContent {
                                clipRect(right = size.width * splitFraction) { this@drawWithContent.drawContent() }
                            }
                        } else {
                            Modifier
                        }
                    ),
                contentScale = ContentScale.Fit
            )
        }

        if (mode == CompareMode.SPLIT && !holdingOriginal) {
            // 分割线：用一个宽度 = fraction 的容器把 2dp 线条推到分界处
            Box(
                modifier = Modifier
                    .fillMaxWidth(splitFraction)
                    .fillMaxHeight()
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(2.dp)
                        .background(Color.White.copy(alpha = 0.9f))
                )
            }
            Text(
                text = "◀ 原图",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )
            Text(
                text = "效果 ▶",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            )
        }

        // 直方图小窗
        if (showHistogram && histogram != null) {
            HistogramView(
                data = histogram,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .width(116.dp)
                    .height(56.dp)
            )
        }

        // 长按看原图提示
        if (holdingOriginal) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "原图 · 松手恢复",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // 吸管模式提示
        if (pickMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC1F6FEB))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "吸管已开启：点画面中性灰区域",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/**
 * 把视图坐标映射成图片内部的归一化坐标（0..1），考虑 ContentScale.Fit 的留黑。
 * 点落在图片外时返回 null。
 */
private fun mapToImage(
    x: Float,
    y: Float,
    viewWidth: Float,
    viewHeight: Float,
    bitmapWidth: Int,
    bitmapHeight: Int
): Pair<Float, Float>? {
    if (viewWidth <= 0f || viewHeight <= 0f || bitmapWidth <= 0 || bitmapHeight <= 0) return null
    val scale = min(viewWidth / bitmapWidth, viewHeight / bitmapHeight)
    val drawWidth = bitmapWidth * scale
    val drawHeight = bitmapHeight * scale
    val offsetX = (viewWidth - drawWidth) / 2f
    val offsetY = (viewHeight - drawHeight) / 2f
    val u = (x - offsetX) / drawWidth
    val v = (y - offsetY) / drawHeight
    return if (u in 0f..1f && v in 0f..1f) u to v else null
}
