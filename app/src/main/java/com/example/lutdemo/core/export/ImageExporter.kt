package com.example.lutdemo.core.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 图片导出器：把位图写进系统相册（MediaStore），可选择保留原始 EXIF。
 *
 * 实现方式：先编码到 cacheDir 临时文件（这样可以先用 ExifInterface 写入 EXIF），
 * 再拷贝到 MediaStore 条目，避免对相册 Uri 做二次 EXIF 写入。
 * 全部是阻塞 IO，请放到 IO 线程调用。
 */
object ImageExporter {

    /** 保存到相册的子目录：Pictures/LUTDemo */
    private const val ALBUM_NAME = "LUTDemo"

    /** 导出格式 */
    enum class Format(val mimeType: String, val extension: String) {
        JPEG("image/jpeg", "jpg"),
        PNG("image/png", "png")
    }

    /** 导出结果 */
    data class Result(
        /** 相册中的 Uri */
        val uri: Uri,
        val displayName: String,
        val relativePath: String
    )

    /**
     * 保存位图到公共相册。
     *
     * @param bitmap      要保存的位图
     * @param format      导出格式
     * @param quality     JPEG 质量 0..100（PNG 忽略此参数）
     * @param exifSource  原始图片 Uri：保留 EXIF 时从这里读取
     * @param keepExif    是否保留原始 EXIF（仅 JPEG 有效）
     * @return 保存结果，包含相册 Uri
     */
    fun save(
        context: Context,
        bitmap: Bitmap,
        format: Format,
        quality: Int,
        exifSource: Uri?,
        keepExif: Boolean
    ): Result {
        val cacheFile = File(
            context.cacheDir,
            "export_" + System.currentTimeMillis() + "." + format.extension
        )
        try {
            // 1) 编码到临时文件
            cacheFile.outputStream().use { out ->
                val ok = bitmap.compress(
                    if (format == Format.JPEG) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG,
                    quality.coerceIn(0, 100),
                    out
                )
                if (!ok) throw IOException("图片编码失败")
            }

            // 2) 可选：把原图 EXIF 写进临时文件（PNG 暂不支持写 EXIF）
            if (keepExif && format == Format.JPEG && exifSource != null) {
                runCatching { copyExif(context, exifSource, cacheFile) }
                // EXIF 写入失败不应阻断导出，直接忽略
            }

            // 3) 插入相册并拷贝数据
            return insertIntoMediaStore(context, cacheFile, format)
        } finally {
            cacheFile.delete()
        }
    }

    /** 插入 MediaStore（API 29+，无需写存储权限） */
    private fun insertIntoMediaStore(context: Context, source: File, format: Format): Result {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = Environment.DIRECTORY_PICTURES + File.separator + ALBUM_NAME
        val displayName = "LUT_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) +
            "." + format.extension

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values)
            ?: throw IOException("无法在相册中创建文件")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("无法打开相册输出流")

            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            return Result(uri, displayName, relativePath)
        } catch (t: Throwable) {
            // 失败时清理半成品条目，避免相册里出现 0 字节文件
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    /**
     * 把原图的关键 EXIF 复制到导出文件。
     *
     * 注意：方向统一写成 NORMAL，因为旋转已经在解码阶段「烘焙」进像素了。
     */
    private fun copyExif(context: Context, source: Uri, targetFile: File) {
        val sourceExif = context.contentResolver.openFileDescriptor(source, "r")?.use { pfd ->
            ExifInterface(pfd.fileDescriptor)
        } ?: return
        val targetExif = ExifInterface(targetFile.absolutePath)

        COPIED_TAGS.forEach { tag ->
            sourceExif.getAttribute(tag)?.let { value ->
                runCatching { targetExif.setAttribute(tag, value) }
            }
        }
        targetExif.setAttribute(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL.toString()
        )
        runCatching { targetExif.saveAttributes() }
    }

    /** 需要原样搬运的 EXIF 标签 */
    private val COPIED_TAGS = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SPECIFICATION,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_EXPOSURE_PROGRAM,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_SOFTWARE
    )
}
