package com.example.lutdemo.core

import android.graphics.Bitmap
import android.graphics.Matrix
import com.example.lutdemo.core.params.Geometry

/**
 * 几何变换：90° 步进旋转 + 水平/垂直翻转。
 *
 * 非破坏性，只在渲染链路里对位图副本做变换；预览与导出共用同一套矩阵，
 * 保证「看到什么就导出什么」。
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
        // 先翻转再旋转：与 UI 上的按钮语义一致（旋转按当前画面方向继续转）
        val matrix = Matrix()
        if (geo.flipHorizontal) matrix.postScale(-1f, 1f)
        if (geo.flipVertical) matrix.postScale(1f, -1f)
        if (geo.rotation != 0) matrix.postRotate(geo.rotation.toFloat())

        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        var result = transformed
        if (requireMutable && !result.isMutable) {
            val mutable = result.copy(Bitmap.Config.ARGB_8888, true)
            if (mutable != null) {
                if (result !== source) result.recycle()
                result = mutable
            }
        }
        return result
    }
}
