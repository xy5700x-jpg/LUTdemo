package com.example.lutdemo.core.watermark

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.example.lutdemo.core.ExifInfo
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 文字水印绘制器。
 *
 * 用 Android 原生 Canvas/Paint 绘制（无第三方库），字号、边距均按图片短边的百分比换算，
 * 保证预览小图与导出原图看起来一致。
 */
object WatermarkRenderer {

    /**
     * 根据配置与 EXIF 解析出最终要绘制的文字。
     *
     * @return 空串表示不需要绘制
     */
    fun resolveText(config: WatermarkConfig, exif: ExifInfo?): String = when (config.mode) {
        WatermarkMode.NONE -> ""
        WatermarkMode.CUSTOM -> config.text.trim()
        // 模板渲染包一层 runCatching：任何 EXIF 异常都不应该让整条渲染链崩溃
        WatermarkMode.EXIF -> runCatching {
            ExifWatermarkFormatter.format(exif, config.template)
        }.getOrDefault("")
    }

    /**
     * 在位图上绘制水印（就地修改）。
     *
     * @param bitmap 目标位图；不可变时会自动复制一份
     * @return 绘制后的位图（可能不是传入的实例）
     */
    fun render(bitmap: Bitmap, config: WatermarkConfig, exif: ExifInfo?): Bitmap {
        val text = resolveText(config, exif)
        val logoPath = config.imagePath?.takeIf { it.isNotBlank() && File(it).isFile }
        if (text.isEmpty() && logoPath == null) return bitmap

        val target: Bitmap = if (bitmap.isMutable) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, true) ?: return bitmap
        }

        val shortSide = min(target.width, target.height).toFloat()
        if (text.isNotEmpty()) {
            drawText(target, text, config, shortSide)
        }
        if (logoPath != null) {
            runCatching { drawLogo(target, config, logoPath, shortSide) }
        }
        return target
    }

    /** 画文字水印（沿用原有逻辑） */
    private fun drawText(target: Bitmap, text: String, config: WatermarkConfig, shortSide: Float) {
        val margin = shortSide * (config.marginPercent.coerceIn(0f, 20f) / 100f)
        val paint = createPaint(config, shortSide)

        // 单行放不下时按比例缩小字号，避免文字被裁掉
        val available = target.width - margin * 2
        val measured = paint.measureText(text)
        if (available > 0f && measured > available) {
            paint.textSize = (paint.textSize * available / measured).coerceAtLeast(6f)
        }

        val metrics = paint.fontMetrics
        val x = when (config.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> {
                paint.textAlign = Paint.Align.LEFT
                margin
            }
            WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> {
                paint.textAlign = Paint.Align.RIGHT
                target.width - margin
            }
            WatermarkPosition.CENTER -> {
                paint.textAlign = Paint.Align.CENTER
                target.width / 2f
            }
        }
        val y = when (config.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> margin - metrics.ascent
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT ->
                target.height - margin - metrics.descent
            WatermarkPosition.CENTER -> target.height / 2f - (metrics.ascent + metrics.descent) / 2f
        }

        Canvas(target).drawText(text, x, y, paint)
    }

    /**
     * 画图片水印（logo）：宽度按短边百分比换算，等比缩放；边距 / 位置独立于文字。
     */
    private fun drawLogo(target: Bitmap, config: WatermarkConfig, path: String, shortSide: Float) {
        val desiredW = (shortSide * (config.imageScalePercent.coerceIn(1f, 60f) / 100f)).roundToInt().coerceAtLeast(8)
        // 先读尺寸算采样率，避免把 4000px 的 logo 原图整个解码进内存
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= desiredW) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, opts) ?: return
        val scaledH = (decoded.height * (desiredW.toFloat() / decoded.width)).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, desiredW, scaledH, true)
        if (scaled !== decoded) decoded.recycle()
        try {
            val margin = shortSide * (config.imageMarginPercent.coerceIn(0f, 20f) / 100f)
            val x = when (config.imagePosition) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> margin
                WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT ->
                    target.width - margin - scaled.width
                WatermarkPosition.CENTER -> (target.width - scaled.width) / 2f
            }
            val y = when (config.imagePosition) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> margin
                WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT ->
                    target.height - margin - scaled.height
                WatermarkPosition.CENTER -> (target.height - scaled.height) / 2f
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (config.imageOpacity.coerceIn(0f, 1f) * 255).roundToInt()
            }
            Canvas(target).drawBitmap(scaled, x, y, paint)
        } finally {
            scaled.recycle()
        }
    }

    /**
     * 创建画笔：字号按短边百分比换算（相对预览图与导出图都成立）。
     *
     * @param shortSide 图片短边像素
     */
    private fun createPaint(config: WatermarkConfig, shortSide: Float): Paint {
        val sizePx = shortSide * (config.fontSizePercent.coerceIn(0.5f, 20f) / 100f)
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = sizePx
            color = config.color
            alpha = (config.alpha.coerceIn(0f, 1f) * 255).toInt()
            isSubpixelText = true
        }
    }
}
