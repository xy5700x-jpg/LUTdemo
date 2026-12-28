package com.example.lutdemo.core

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface

/**
 * 位图加载工具：按最大边长做采样解码，并根据 EXIF 方向自动旋正。
 *
 * 所有方法都在调用方的线程执行，请放到 IO 线程调用。
 */
object BitmapLoader {

    /**
     * 按 [maxSize]（长边像素上限）采样解码。
     *
     * @param maxSize 长边上限；传 null 表示不采样（慎用，容易 OOM）
     * @param mutable 是否要求返回的 Bitmap 可变（导出流程需要就地修改，省一份内存）
     * @return 解码并旋正后的位图；失败返回 null
     */
    fun decode(
        resolver: ContentResolver,
        uri: Uri,
        maxSize: Int?,
        mutable: Boolean = false
    ): Bitmap? {
        val bounds = decodeBounds(resolver, uri) ?: return null
        val sample = calculateInSampleSize(bounds.first, bounds.second, maxSize)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = mutable
        }
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        val orientation = ExifReader.readOrientation(resolver, uri)
        return applyOrientation(raw, orientation, mutable)
    }

    /** 只读取宽高（不真正解码像素） */
    fun decodeBounds(resolver: ContentResolver, uri: Uri): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        return if (options.outWidth > 0 && options.outHeight > 0) {
            options.outWidth to options.outHeight
        } else {
            null
        }
    }

    /**
     * 计算采样率：保证解码后的长边不超过 [maxSize]。
     * 返回 2 的幂，符合 BitmapFactory 的最优取值。
     */
    fun calculateInSampleSize(width: Int, height: Int, maxSize: Int?): Int {
        if (maxSize == null || maxSize <= 0) return 1
        var sample = 1
        var longSide = maxOf(width, height)
        while (longSide / sample > maxSize) {
            sample *= 2
        }
        return sample
    }

    /**
     * 依据 EXIF 方向把位图旋正/翻转。
     *
     * @return 方向为 NORMAL 时原样返回；否则返回旋转后的新位图（原图会被回收）
     */
    fun applyOrientation(source: Bitmap, orientation: Int, mutable: Boolean): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return source
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            val result = if (mutable && !rotated.isMutable) {
                rotated.copy(Bitmap.Config.ARGB_8888, true) ?: rotated
            } else {
                rotated
            }
            if (result !== source) source.recycle()
            if (result !== rotated) rotated.recycle()
            result
        }.getOrElse { source }
    }
}
