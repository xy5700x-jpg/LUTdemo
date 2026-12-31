package com.example.lutdemo.core.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min

/**
 * 前后对比拼图：把「原图」和「效果图」横向或纵向拼成一张图，带「原图 / 效果」角标。
 * 适合发社交媒体做 Before / After。
 */
object CompareExporter {

    enum class Layout(val label: String) {
        HORIZONTAL("左右拼图"),
        VERTICAL("上下拼图")
    }

    /**
     * 生成拼图（不修改入参）。
     *
     * @param before 原图（任意分辨率）
     * @param after  效果图；与 before 尺寸不同时会按 before 的尺寸对齐
     */
    fun compose(before: Bitmap, after: Bitmap, layout: Layout, labels: Boolean = true): Bitmap {
        val afterSized = if (after.width == before.width && after.height == before.height) {
            after
        } else {
            Bitmap.createScaledBitmap(after, before.width, before.height, true)
        }
        val w = before.width
        val h = before.height
        val gap = max(2, (min(w, h) * 0.012f).toInt())
        val outW = if (layout == Layout.HORIZONTAL) w * 2 + gap else w
        val outH = if (layout == Layout.HORIZONTAL) h else h * 2 + gap
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF111111.toInt())
        val dstBefore: Rect
        val dstAfter: Rect
        if (layout == Layout.HORIZONTAL) {
            dstBefore = Rect(0, 0, w, h)
            dstAfter = Rect(w + gap, 0, w + gap + w, h)
        } else {
            dstBefore = Rect(0, 0, w, h)
            dstAfter = Rect(0, h + gap, w, h + gap + h)
        }
        canvas.drawBitmap(before, null, dstBefore, BitmapPaint.SMOOTH)
        canvas.drawBitmap(afterSized, null, dstAfter, BitmapPaint.SMOOTH)
        if (labels) {
            drawLabel(canvas, dstBefore, "原图")
            drawLabel(canvas, dstAfter, "效果")
        }
        if (afterSized !== after) afterSized.recycle()
        return out
    }

    private object BitmapPaint {
        val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG)
    }

    private fun drawLabel(canvas: Canvas, area: Rect, text: String) {
        val size = max(12f, min(area.width(), area.height()) * 0.035f)
        val padH = size * 0.6f
        val padV = size * 0.35f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = size
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tw = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        val boxW = tw + padH * 2
        val boxH = (fm.descent - fm.ascent) + padV * 2
        val margin = size * 0.8f
        val left = area.left + margin
        val top = area.top + margin
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
        canvas.drawRoundRect(left, top, left + boxW, top + boxH, boxH / 2f, boxH / 2f, bg)
        canvas.drawText(text, left + padH, top + padV - fm.ascent, textPaint)
    }
}
