package com.example.lutdemo.core.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.lutdemo.core.ExifInfo
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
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
        val relativePath: String,
        /** 未做任何编辑时直接复制原文件字节（零重新压缩） */
        val losslessCopy: Boolean = false,
        /** 内存不足触发兜底降采样时为 true */
        val downscaled: Boolean = false
    )

    /**
     * 保存位图到公共相册。
     *
     * @param bitmap      要保存的位图
     * @param format      导出格式
     * @param quality     JPEG 质量 0..100（PNG 忽略此参数）
     * @param exifSource  原始图片 Uri：保留 EXIF 时从这里读取（RAW 可能读不到，会回退到 exifInfo）
     * @param keepExif    是否保留原始 EXIF（仅 JPEG 有效）
     * @param exifInfo    已经解析好的拍摄参数；源图 EXIF 缺失的字段用这里补齐（RAW 导出尤其需要）
     * @return 保存结果，包含相册 Uri
     */
    fun save(
        context: Context,
        bitmap: Bitmap,
        format: Format,
        quality: Int,
        exifSource: Uri?,
        keepExif: Boolean,
        exifInfo: ExifInfo? = null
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
            if (keepExif && format == Format.JPEG) {
                runCatching { writeExif(context, exifSource, cacheFile, exifInfo) }
                // EXIF 写入失败不应阻断导出，直接忽略
            }

            // 3) 插入相册并拷贝数据
            return insertIntoMediaStore(context, cacheFile, format)
        } finally {
            cacheFile.delete()
        }
    }

    /**
     * 判断原图的容器格式（只认 JPEG / PNG，看文件头魔数）。
     * 用于「未编辑时原图无损直出」：只有导出格式与原图一致才允许直接复制字节。
     */
    fun detectSourceFormat(resolver: android.content.ContentResolver, uri: Uri): Format? {
        val header = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(8)
                val n = input.read(buf)
                if (n > 0) buf.copyOf(n) else null
            }
        }.getOrNull() ?: return null
        return when {
            header.size >= 3 && (header[0].toInt() and 0xFF) == 0xFF &&
                (header[1].toInt() and 0xFF) == 0xD8 &&
                (header[2].toInt() and 0xFF) == 0xFF -> Format.JPEG
            header.size >= 8 && (header[0].toInt() and 0xFF) == 0x89 &&
                header[1] == 'P'.code.toByte() && header[2] == 'N'.code.toByte() &&
                header[3] == 'G'.code.toByte() -> Format.PNG
            else -> null
        }
    }

    /**
     * 原图无损直出：把源文件字节原样写入相册（含原始 EXIF、ICC 与压缩数据），
     * 不解码、不重新编码，因此没有任何代际损失。
     */
    fun copyOriginal(context: Context, source: Uri, format: Format): Result {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = Environment.DIRECTORY_PICTURES + File.separator + ALBUM_NAME
        val displayName = "LUT_原图_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) +
            "." + format.extension
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val target = resolver.insert(collection, values)
            ?: throw IOException("无法在相册中创建文件")
        try {
            resolver.openInputStream(source)?.use { input ->
                resolver.openOutputStream(target)?.use { output -> input.copyTo(output) }
            } ?: throw IOException("无法读取原图")
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(target, done, null, null)
            return Result(target, displayName, relativePath, losslessCopy = true)
        } catch (t: Throwable) {
            runCatching { resolver.delete(target, null, null) }
            throw t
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
     * 把拍摄参数写进导出文件。
     *
     * 1. 先从源图（JPG 等）整组复制关键标签；
     * 2. 源图读不到（例如 RAW 容器）或个别标签缺失时，用已经解析好的 [ExifInfo] 补齐；
     * 3. 方向统一写成 NORMAL，因为旋转已经在解码阶段「烘焙」进像素了。
     */
    private fun writeExif(
        context: Context,
        source: Uri?,
        targetFile: File,
        exifInfo: ExifInfo?
    ) {
        val targetExif = ExifInterface(targetFile.absolutePath)

        if (source != null) {
            runCatching {
                val sourceExif = context.contentResolver.openFileDescriptor(source, "r")?.use { pfd ->
                    ExifInterface(pfd.fileDescriptor)
                }
                sourceExif?.let { exif ->
                    COPIED_TAGS.forEach { tag ->
                        exif.getAttribute(tag)?.let { value ->
                            runCatching { targetExif.setAttribute(tag, value) }
                        }
                    }
                }
            }
        }

        if (exifInfo != null) {
            fun fill(tag: String, value: String?) {
                if (!value.isNullOrBlank() && targetExif.getAttribute(tag).isNullOrBlank()) {
                    runCatching { targetExif.setAttribute(tag, value) }
                }
            }
            fill(ExifInterface.TAG_MAKE, exifInfo.make)
            fill(ExifInterface.TAG_MODEL, exifInfo.model)
            fill(ExifInterface.TAG_LENS_MODEL, exifInfo.lens)
            fill(ExifInterface.TAG_F_NUMBER, exifInfo.fNumber?.let(::formatDecimal))
            fill(ExifInterface.TAG_EXPOSURE_TIME, exifInfo.exposureTime?.let(::formatDecimal))
            fill(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, exifInfo.iso?.toString())
            fill(ExifInterface.TAG_FOCAL_LENGTH, exifInfo.focalLength?.let(::formatRational))
            fill(ExifInterface.TAG_DATETIME_ORIGINAL, exifInfo.dateTime)
        }

        targetExif.setAttribute(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL.toString()
        )
        runCatching { targetExif.saveAttributes() }
    }

    /**
     * 小数转普通十进制字符串（避免 1.8E-4 这种科学计数法）。
     *
     * 注意：ExifInterface 对 FNumber / ExposureTime 等兼容标签会先 Double.parseDouble 再转分数，
     * 所以这里必须写十进制（"0.004"），不能写 "1/250"，否则会被当成非法值丢弃。
     */
    private fun formatDecimal(value: Double): String =
        BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString()

    /**
     * 焦距等普通 RATIONAL 标签不接受纯小数：ExifInterface 会按字符串猜格式，
     * 必须写成 "35/1" 这种分数形式才会被识别成 RATIONAL。
     */
    private fun formatRational(value: Double): String {
        val scaled = BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP)
            .movePointRight(4).toLong()
        if (scaled <= 0L) return "0/1"
        var a = scaled
        var b = 10_000L
        while (b != 0L) {
            val t = a % b
            a = b
            b = t
        }
        return "${scaled / a}/${10_000L / a}"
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
