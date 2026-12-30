package com.example.lutdemo.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.example.lutdemo.core.params.Geometry
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 几何变换：裁剪 / 拉直 / 透视 / 90° 旋转 / 翻转。
 *
 * 非破坏性，只在渲染链路里对位图副本做变换；预览与导出共用同一套矩阵，
 * 保证「看到什么就导出什么」。
 *
 * 处理顺序：裁剪（归一化坐标，基于源图）→ 拉直（自动放大避免黑角）→ 透视
 * → 90° 步进旋转 → 水平 / 垂直翻转。
 */
object GeometryTransformer {

    /**
     * 对位图应用几何变换。
     *
     * @param requireMutable 是否需要返回可变位图（导出要就地改像素）
     * @return 几何为恒等时返回原实例（必要时复制为可变）；否则返回新位图，调用方负责回收旧实例
     */
    fun transform(source: Bitmap, geometry: Geometry, requireMutable: Boolean = true): Bitmap {
        val geo = geometry.normalized()
        if (geo.isIdentity) {
            return if (requireMutable && !source.isMutable) {
                source.copy(Bitmap.Config.ARGB_8888, true) ?: source
            } else {
                source
            }
        }

        var current = source
        var owned = false
        fun replace(next: Bitmap) {
            if (next === current) return
            if (owned) current.recycle()
            current = next
            owned = true
        }

        // 1) 裁剪（基于源图的归一化矩形）
        val crop = geo.crop
        if (crop != null && !crop.isFullFrame) {
            val w = current.width
            val h = current.height
            val left = (crop.left * w).roundToInt().coerceIn(0, w - 1)
            val top = (crop.top * h).roundToInt().coerceIn(0, h - 1)
            val right = (crop.right * w).roundToInt().coerceIn(left + 1, w)
            val bottom = (crop.bottom * h).roundToInt().coerceIn(top + 1, h)
            replace(Bitmap.createBitmap(current, left, top, right - left, bottom - top))
        }

        // 2) 拉直：绕中心旋转并放大到刚好覆盖原画幅（不露黑角）
        if (geo.straighten != 0f) {
            val w = current.width
            val h = current.height
            val rad = Math.toRadians(geo.straighten.toDouble())
            val c = abs(cos(rad)).toFloat().coerceAtLeast(0.001f)
            val s = abs(sin(rad)).toFloat()
            val scale = max((w * c + h * s) / w, (w * s + h * c) / h)
            val matrix = Matrix()
            matrix.postRotate(geo.straighten, w / 2f, h / 2f)
            matrix.postScale(scale, scale, w / 2f, h / 2f)
            replace(Bitmap.createBitmap(current, 0, 0, w, h, matrix, true))
        }

        // 3) 透视矫正：把「外扩的四边形」映射回输出矩形（采样坐标越界即自动放大裁边）
        if (geo.perspectiveV != 0f || geo.perspectiveH != 0f) {
            val w = current.width
            val h = current.height
            val kx = geo.perspectiveH / 100f * 0.25f
            val ky = geo.perspectiveV / 100f * 0.25f
            val srcPts = floatArrayOf(
                -kx * w, -ky * h,
                w + kx * w, -ky * h,
                w.toFloat(), h.toFloat(),
                0f, h.toFloat()
            )
            val dstPts = floatArrayOf(
                0f, 0f,
                w.toFloat(), 0f,
                w.toFloat(), h.toFloat(),
                0f, h.toFloat()
            )
            val matrix = Matrix()
            if (matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
                val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(current, matrix, paint)
                replace(output)
            }
        }

        // 4) 90° 步进旋转 / 翻转：先翻转再旋转（与 UI 按钮语义一致）
        if (geo.rotation != 0 || geo.flipHorizontal || geo.flipVertical) {
            val matrix = Matrix()
            if (geo.flipHorizontal) matrix.postScale(-1f, 1f)
            if (geo.flipVertical) matrix.postScale(1f, -1f)
            if (geo.rotation != 0) matrix.postRotate(geo.rotation.toFloat())
            replace(Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true))
        }

        var result = current
        if (requireMutable && !result.isMutable) {
            val mutable = result.copy(Bitmap.Config.ARGB_8888, true)
            if (mutable != null) {
                if (owned) result.recycle()
                result = mutable
            }
        }
        return result
    }
}
