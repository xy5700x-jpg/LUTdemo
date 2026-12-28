package com.example.lutdemo.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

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
 * @param fraction 左侧显示原图的比例 0f..1f（由内部维护，可通过 [onFractionChange] 联动外部）
 */
@Composable
fun CompareView(
    original: Bitmap,
    processed: Bitmap,
    mode: CompareMode,
    modifier: Modifier = Modifier,
    fraction: Float = 0.5f,
    onFractionChange: (Float) -> Unit = {}
) {
    var splitFraction by remember { mutableFloatStateOf(fraction) }

    fun updateFraction(value: Float) {
        splitFraction = value.coerceIn(0f, 1f)
        onFractionChange(splitFraction)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0E1115))
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    val width = size.width.toFloat()
                    if (width > 0f) {
                        updateFraction(change.position.x / width)
                        change.consume()
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat()
                    if (width > 0f) updateFraction(offset.x / width)
                }
            }
            .clipToBounds()
    ) {
        // 效果图始终铺满（作为底层）
        if (mode != CompareMode.ORIGINAL) {
            Image(
                bitmap = processed.asImageBitmap(),
                contentDescription = "处理后的预览",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
        // 原图只画左侧部分
        if (mode != CompareMode.PROCESSED) {
            Image(
                bitmap = original.asImageBitmap(),
                contentDescription = "原图预览",
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val right = if (mode == CompareMode.ORIGINAL) size.width else size.width * splitFraction
                        clipRect(right = right) { this@drawWithContent.drawContent() }
                    },
                contentScale = ContentScale.Fit
            )
        }

        if (mode == CompareMode.SPLIT) {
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
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            )
        }
    }
}
