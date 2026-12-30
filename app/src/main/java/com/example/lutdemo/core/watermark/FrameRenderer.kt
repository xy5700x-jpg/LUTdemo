package com.example.lutdemo.core.watermark

import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.params.FrameConfig
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 留白画框 + EXIF 参数文字（拍立得 / 白边风格）。
 *
 * 版面计算抽成纯函数 [layout]，方便单元测试；绘制用原生 Canvas，
 * 所有尺寸都按短边百分比换算，预览图与导出原图比例一致。
 */
object FrameRenderer {

    /** 画框版面：最终尺寸与边框厚度 */
    data class Layout(
        val width: Int,
        val height: Int,
        val border: Int,
        val bottomExtra: Int
    )

    /** 计算画框版面；不启用时返回 null */
    fun layout(width: Int, height: Int, config: FrameConfig): Layout? {
        if (!config.enabled || width <= 0 || height <= 0) return null
        val shortSide = min(width, height).toFloat()
        val border = (shortSide * config.borderPercent.coerceIn(0f, 20f) / 100f).roundToInt().coerceAtLeast(1)
        val bottomExtra = if (config.caption) {
            (shortSide * config.captionPercent.coerceIn(0f, 20f) / 100f).roundToInt().coerceAtLeast(0)
        } else 0
        return Layout(
            width = width + border * 2,
            height = height + border * 2 + bottomExtra,
            border = border,
            bottomExtra = bottomExtra
        )
    }

    /**
     * 在位图外层套上画框并写入 EXIF 文字，返回新位图（原图不回收，调用方处理）。
     * 不启用或无法创建时返回原图。
     */
    fun apply(bitmap: android.graphics.Bitmap, config: FrameConfig, exif: ExifInfo?): android.graphics.Bitmap {
        val layout = layout(bitmap.width, bitmap.height, config) ?: return bitmap
        val output = runCatching {
            android.graphics.Bitmap.createBitmap(layout.width, layout.height, android.graphics.Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return bitmap

        val canvas = android.graphics.Canvas(output)
        canvas.drawColor(config.color)

        val border = layout.border
        canvas.drawBitmap(bitmap, border.toFloat(), border.toFloat(), null)

        if (config.caption && layout.bottomExtra > 0) {
            val text = runCatching {
                ExifWatermarkFormatter.format(exif, config.captionTemplate)
            }.getOrDefault("")
            if (text.isNotBlank()) {
                val shortSide = min(bitmap.width, bitmap.height).toFloat()
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = config.captionColor
                    textSize = shortSide * config.captionSizePercent.coerceIn(0.5f, 8f) / 100f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isSubpixelText = true
                }
                // 文字过长时按比例缩小
                val available = (layout.width - border * 2).toFloat()
                val measured = paint.measureText(text)
                if (measured > available && available > 0f) {
                    paint.textSize = (paint.textSize * available / measured).coerceAtLeast(6f)
                }
                val metrics = paint.fontMetrics
                val centerY = bitmap.height + border * 2 + layout.bottomExtra / 2f
                val baseline = centerY - (metrics.ascent + metrics.descent) / 2f
                canvas.drawText(text, layout.width / 2f, baseline, paint)
            }
        }
        return output
    }
}
