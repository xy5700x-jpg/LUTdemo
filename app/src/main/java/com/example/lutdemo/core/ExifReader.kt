package com.example.lutdemo.core

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream

/**
 * EXIF 读取器。
 *
 * 通过 ContentResolver 打开文件描述符后用官方 [ExifInterface] 解析，
 * 所有字段在同一个 use 块内读完，避免描述符关闭后再访问。
 */
object ExifReader {

    /**
     * 读取指定 Uri 的 EXIF 摘要。
     *
     * @return 解析成功返回 [ExifInfo]；文件不含 EXIF 或解析失败时返回 [ExifInfo.EMPTY]
     */
    fun read(context: Context, uri: Uri): ExifInfo = read(context.contentResolver, uri)

    /** [read] 的 ContentResolver 版本，便于在纯后台工具类中复用 */
    fun read(resolver: ContentResolver, uri: Uri): ExifInfo {
        return runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                parse(ExifInterface(pfd.fileDescriptor))
            }
        }.getOrNull() ?: ExifInfo.EMPTY
    }

    /**
     * 从内存中的图片字节读取 EXIF（RAW 内嵌的 JPEG 预览用）。
     * 解析失败时返回 [ExifInfo.EMPTY]。
     */
    fun readFromBytes(bytes: ByteArray): ExifInfo {
        return runCatching {
            parse(ExifInterface(ByteArrayInputStream(bytes)))
        }.getOrNull() ?: ExifInfo.EMPTY
    }

    /**
     * 只读取方向常量（解码位图时做旋转校正用），失败时返回 [ExifInterface.ORIENTATION_NORMAL]。
     */
    fun readOrientation(resolver: ContentResolver, uri: Uri): Int {
        return runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                ExifInterface(pfd.fileDescriptor).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    }

    /** 把 [ExifInterface] 转换成 [ExifInfo] */
    private fun parse(exif: ExifInterface): ExifInfo {
        val fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
        val exposure = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
        val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
        val iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, -1)
            .takeIf { it > 0 }
            ?: exif.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, -1).takeIf { it > 0 }

        return ExifInfo(
            make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trimOrNull(),
            model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trimOrNull(),
            lens = (exif.getAttribute(ExifInterface.TAG_LENS_MODEL)
                ?: exif.getAttribute(ExifInterface.TAG_LENS_SPECIFICATION))?.trimOrNull(),
            fNumber = fNumber.takeIf { it > 0.0 },
            exposureTime = exposure.takeIf { it > 0.0 },
            iso = iso,
            focalLength = focal.takeIf { it > 0.0 },
            dateTime = (exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME))?.trimOrNull(),
            orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        )
    }

    /** 空串转 null，避免水印模板里出现无意义的空片段 */
    private fun String.trimOrNull(): String? = trim().takeIf { it.isNotEmpty() }
}
