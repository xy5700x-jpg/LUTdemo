package com.example.lutdemo.core.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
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
 * 支持格式：
 * - JPG：优先走内置 libjpeg-turbo（4:4:4 色度不降采样，可选质量），不可用时回退系统编码
 * - PNG：无损 8bit
 * - TIFF：16bit RGB 未压缩（无损；由 [Tiff16Writer] 流式写出）
 *
 * 导出选项统一由 [ExportSettings] 控制：长边尺寸、命名模板、相册子目录、是否保留 EXIF / GPS。
 * 实现上先编码到 cacheDir 临时文件，再插入 MediaStore 拷贝数据，避免对相册 Uri 二次写入 EXIF。
 * 全部是阻塞 IO，请放到 IO 线程调用。
 */
object ImageExporter {

    /** 默认相册子目录：Pictures/LUTDemo */
    const val DEFAULT_ALBUM = "LUTDemo"

    /** 导出格式 */
    enum class Format(val mimeType: String, val extension: String) {
        JPEG("image/jpeg", "jpg"),
        PNG("image/png", "png"),
        TIFF("image/tiff", "tiff")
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
        val downscaled: Boolean = false,
        /** 按导出设置主动缩小了长边 */
        val resized: Boolean = false,
        /** 实际使用的编码器说明（如 "JPEG 4:4:4"） */
        val encoder: String = ""
    )

    /**
     * 保存位图到公共相册。
     *
     * @param settings 导出选项；null 时使用默认（JPG 质量 100、保留 EXIF、原尺寸、默认命名）
     */
    fun save(
        context: Context,
        bitmap: Bitmap,
        format: Format,
        quality: Int,
        exifSource: Uri?,
        keepExif: Boolean,
        exifInfo: ExifInfo? = null,
        settings: ExportSettings? = null,
        seq: Int = 0
    ): Result {
        val cacheFile = File(
            context.cacheDir,
            "export_" + System.currentTimeMillis() + "." + format.extension
        )
        try {
            val encoder = encodeToFile(bitmap, format, quality, cacheFile, settings?.jpeg444 ?: true)
            // 色彩管理 / 版权元数据：只在已编码的 JPEG 字节流上插 APP1/APP2 段，不重新压缩像素
            if (format == Format.JPEG) {
                val icc = settings?.embedIcc == true
                val rights = settings?.copyright.orEmpty()
                if (icc || rights.isNotBlank()) {
                    val space = if (settings?.colorSpace == "Display P3") {
                        ColorManagement.Space.DISPLAY_P3
                    } else ColorManagement.Space.SRGB
                    val decorated = ColorManagement.decorate(
                        cacheFile.readBytes(), space, icc, rights, rights
                    )
                    cacheFile.writeBytes(decorated)
                }
            }
            // 仅 JPEG 支持通过 ExifInterface 写 EXIF（PNG / TIFF 不处理）
            if (keepExif && format == Format.JPEG) {
                runCatching {
                    writeExif(
                        context, exifSource, cacheFile, exifInfo,
                        keepGps = settings?.keepGps ?: false
                    )
                }
                // EXIF 写入失败不应阻断导出，直接忽略
            }
            val (displayName, relativePath) = resolveTarget(context, exifSource, exifInfo, bitmap, format, settings, seq)
            return insertFile(context, cacheFile, format, displayName, relativePath).copy(encoder = encoder)
        } finally {
            cacheFile.delete()
        }
    }

    /**
     * 把已经编码好的文件写进相册（TIFF 16bit 等由调用方流式写出的临时文件用）。
     */
    fun insertFile(
        context: Context,
        source: File,
        format: Format,
        displayName: String,
        relativePath: String
    ): Result {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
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
                source.inputStream().use { input -> input.copyTo(out, 1 shl 16) }
            } ?: throw IOException("无法打开相册输出流")
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            return Result(uri, displayName, relativePath)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    /** 计算导出文件名与相册相对目录 */
    fun resolveTarget(
        context: Context,
        exifSource: Uri?,
        exifInfo: ExifInfo?,
        bitmap: Bitmap,
        format: Format,
        settings: ExportSettings?,
        seq: Int = 0
    ): Pair<String, String> {
        val pattern = settings?.fileNamePattern ?: FileNameTemplate.DEFAULT_PATTERN
        val sourceName = exifSource?.let { queryDisplayName(context, it) }
        val base = FileNameTemplate.resolve(
            pattern = pattern,
            exif = exifInfo,
            sourceName = sourceName,
            width = bitmap.width,
            height = bitmap.height,
            seq = seq
        )
        val subFolder = FileNameTemplate.sanitizeSubFolder(settings?.subFolder ?: DEFAULT_ALBUM)
        val relativePath = Environment.DIRECTORY_PICTURES + File.separator + subFolder
        return "${base}.${format.extension}" to relativePath
    }

    /** 把位图编码到目标文件，返回编码器说明 */
    private fun encodeToFile(
        bitmap: Bitmap,
        format: Format,
        quality: Int,
        target: File,
        jpeg444: Boolean
    ): String {
        return when (format) {
            Format.JPEG -> {
                // 优先 libjpeg-turbo：4:4:4 色度 + 精确 DCT，画质优于系统编码
                if (jpeg444 && NativeJpeg.encode(bitmap, quality, true, target.absolutePath)) {
                    "JPEG 4:4:4"
                } else {
                    target.outputStream().use { out ->
                        val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(0, 100), out)
                        if (!ok) throw IOException("图片编码失败")
                    }
                    "JPEG"
                }
            }

            Format.PNG -> {
                target.outputStream().use { out ->
                    val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    if (!ok) throw IOException("图片编码失败")
                }
                "PNG"
            }

            Format.TIFF -> {
                // 从 8bit 位图写 16bit TIFF（调用方没有走 16bit 管线时的兜底）
                writeTiff16FromBitmap(bitmap, target)
                "TIFF 16bit"
            }
        }
    }

    /** 把 8bit 位图按 16bit 写出（v*257，无损扩位） */
    fun writeTiff16FromBitmap(bitmap: Bitmap, target: File, exif: ExifInfo? = null) {
        val width = bitmap.width
        val height = bitmap.height
        Tiff16Writer(
            file = target,
            width = width,
            height = height,
            make = exif?.make,
            model = exif?.model
        ).use { writer ->
            val bandRows = (1_000_000 / width.coerceAtLeast(1)).coerceAtLeast(1)
            val pixels = IntArray(width * bandRows)
            val r16 = ShortArray(width * bandRows)
            val g16 = ShortArray(width * bandRows)
            val b16 = ShortArray(width * bandRows)
            var y = 0
            while (y < height) {
                val rows = minOf(bandRows, height - y)
                val count = width * rows
                bitmap.getPixels(pixels, 0, width, 0, y, width, rows)
                for (i in 0 until count) {
                    val p = pixels[i]
                    r16[i] = ((((p shr 16) and 0xFF) * 257)).toShort()
                    g16[i] = ((((p shr 8) and 0xFF) * 257)).toShort()
                    b16[i] = (((p and 0xFF) * 257)).toShort()
                }
                for (row in 0 until rows) {
                    writer.writeRow(
                        r16.copyOfRange(row * width, row * width + width),
                        g16.copyOfRange(row * width, row * width + width),
                        b16.copyOfRange(row * width, row * width + width)
                    )
                }
                y += rows
            }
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
    fun copyOriginal(
        context: Context,
        source: Uri,
        format: Format,
        settings: ExportSettings? = null,
        exifInfo: ExifInfo? = null
    ): Result {
        val resolver = context.contentResolver
        val exif = exifInfo
        val pattern = settings?.fileNamePattern ?: "LUT_原图_{date}_{time}"
        val sourceName = queryDisplayName(context, source)
        val base = FileNameTemplate.resolve(pattern, exif, sourceName, 0, 0)
        val subFolder = FileNameTemplate.sanitizeSubFolder(settings?.subFolder ?: DEFAULT_ALBUM)
        val relativePath = Environment.DIRECTORY_PICTURES + File.separator + subFolder
        val displayName = "${base}.${format.extension}"
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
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
                resolver.openOutputStream(target)?.use { output -> input.copyTo(output, 1 shl 16) }
            } ?: throw IOException("无法读取原图")
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(target, done, null, null)
            return Result(target, displayName, relativePath, losslessCopy = true)
        } catch (t: Throwable) {
            runCatching { resolver.delete(target, null, null) }
            throw t
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    /**
     * 把拍摄参数写进导出文件。
     *
     * 1. 先从源图（JPG 等）整组复制关键标签；
     * 2. 源图读不到（例如 RAW 容器）或个别标签缺失时，用已经解析好的 [ExifInfo] 补齐；
     * 3. 方向统一写成 NORMAL，因为旋转已经在解码阶段「烘焙」进像素了；
     * 4. GPS 默认剥离（隐私），只有 [keepGps] 为 true 时才从源图复制位置标签。
     */
    private fun writeExif(
        context: Context,
        source: Uri?,
        targetFile: File,
        exifInfo: ExifInfo?,
        keepGps: Boolean
    ) {
        val targetExif = ExifInterface(targetFile.absolutePath)

        if (source != null) {
            runCatching {
                val sourceExif = context.contentResolver.openFileDescriptor(source, "r")?.use { pfd ->
                    ExifInterface(pfd.fileDescriptor)
                }
                sourceExif?.let { exif ->
                    val tags = if (keepGps) COPIED_TAGS + GPS_TAGS else COPIED_TAGS
                    tags.forEach { tag ->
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

    /** 需要原样搬运的 EXIF 标签（不含位置信息） */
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

    /** 位置信息标签（仅在用户显式选择「保留 GPS」时复制） */
    private val GPS_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD
    )

    /** 占位：兼容旧调用（旧代码里用过的日期格式化） */
    @Suppress("unused")
    private fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
}
