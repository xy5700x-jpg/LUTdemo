package com.example.lutdemo.core.raw

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.example.lutdemo.core.BitmapLoader
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.ExifReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Android 层的 RAW 加载器：把 SAF 的 Uri 落到临时文件 → 内存映射 →
 * [RawContainer] 解析元数据并挑出分辨率最高的内嵌 JPEG → 解码成 Bitmap。
 *
 * 为什么先复制到临时文件：ContentProvider 返回的文件描述符不保证可随机访问 / 可 mmap，
 * 而 RAW 解析需要在文件里来回定位 IFD 与 JPEG 段。临时文件放在应用私有缓存目录，
 * 解析完成即删除，不占长期空间，也不需要任何存储权限。
 *
 * 解码顺序：
 * 1. [NativeRaw]（LibRaw JNI）原生解码——索尼 ARW 全系列（未压缩 / ARW2 / ARQ 无损压缩）、
 *    CR2 / CR3 / NEF / RAF / ORF / RW2 等直接解出传感器全分辨率；
 * 2. DNG 走自研 [DngDecoder] 兜底；
 * 3. 以上都失败时，回退到内嵌最高分辨率 JPEG 预览。
 *
 * 预览用半尺寸原生解码（长边仍远高于内嵌预览），导出按传感器全分辨率解码；
 * 全尺寸内存不足时自动退回半尺寸并标记 downscaled，由导出提示用户。
 */
object RawLoader {

    /** 交给上层的结果 */
    data class RawLoaded(
        val bitmap: Bitmap,
        val exif: ExifInfo,
        val info: RawInfo
    )

    /** 明显不是 RAW 的常见后缀：遇到这些不再读文件头 */
    private val NON_RAW_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff"
    )

    private val NON_RAW_MIMES = setOf(
        "image/jpeg", "image/png", "image/webp", "image/gif", "image/bmp",
        "image/heic", "image/heif", "image/avif", "image/tiff"
    )

    /**
     * 判断一个 Uri 是否是需要按 RAW 流程加载的文件。
     *
     * 顺序：后缀 → MIME → 文件头魔数。不带后缀、MIME 又是
     * `application/octet-stream` 的文件（部分文件管理器会这样返回）也能通过魔数识别。
     */
    fun isRaw(resolver: ContentResolver, uri: Uri): Boolean {
        val name = queryDisplayName(resolver, uri)
        val mime = runCatching { resolver.getType(uri) }.getOrNull()
        if (RawContainer.kindForName(name) != null) return true
        if (RawContainer.kindForMime(mime) != null) return true
        val ext = name?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        if (ext.isNotEmpty() && ext in NON_RAW_EXTENSIONS) return false
        if (mime != null && mime.lowercase(Locale.US) in NON_RAW_MIMES) return false
        val header = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(32)
                val n = input.read(buf)
                if (n > 0) buf.copyOf(n) else null
            }
        }.getOrNull() ?: return false
        return RawContainer.kindForHeader(header) != null
    }

    /**
     * 解析 RAW 并解码出用于编辑 / 导出的位图。
     *
     * 按像素数从大到小依次尝试内嵌 JPEG，第一个能解码成功的即采用
     * （解码失败自动换下一个：比如某些文件里混着无损 JPEG 数据段）。
     *
     * @param maxSize 长边上限；null 表示不采样
     * @param mutable 导出时需要可变位图，省一次拷贝
     * @return 无法读取 / 没有可用预览 / 预览解码失败时返回 null
     */
    suspend fun load(
        resolver: ContentResolver,
        uri: Uri,
        maxSize: Int?,
        mutable: Boolean = false
    ): RawLoaded? = withContext(Dispatchers.IO) {
        val name = queryDisplayName(resolver, uri)
        val mime = runCatching { resolver.getType(uri) }.getOrNull()
        var temp: File? = null
        try {
            temp = File.createTempFile("raw_", ".bin")
            resolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output, 1 shl 20) }
            } ?: return@withContext null

            RandomAccessFile(temp, "r").use { raf ->
                val size = raf.length()
                if (size < 16L || size > Int.MAX_VALUE.toLong()) return@withContext null
                val mapped = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, size)

                val headerLen = minOf(32L, size).toInt()
                val header = ByteArray(headerLen)
                mapped.duplicate().get(header)
                val kind = RawContainer.detectKind(name, mime, header)
                    ?: return@withContext null

                val metadata = runCatching { RawContainer.readMetadata(mapped, kind) }
                    .getOrElse { RawContainer.Metadata() }

                // LibRaw 原生解码：索尼 ARW（未压缩 / ARW2 12bit 压缩 / ARQ 无损压缩）以及
                // CR2 / CR3 / NEF / RAF / ORF / RW2 等，直接解出传感器全分辨率
                val native = decodeNative(temp, maxSize, mutable, kind, metadata)
                if (native != null) return@withContext native

                // DNG 兜底：自研解码器，覆盖 LibRaw 不可用或未支持的特殊 DNG
                if (kind == RawContainer.Kind.DNG) {
                    val decoded = runCatching { DngDecoder.decode(mapped, maxSize) }.getOrNull()
                    if (decoded != null) {
                        var bitmap = Bitmap.createBitmap(
                            decoded.width, decoded.height, Bitmap.Config.ARGB_8888
                        )
                        bitmap.setPixels(
                            decoded.argb, 0, decoded.width, 0, 0, decoded.width, decoded.height
                        )
                        // 预览降采样因子是 2 的幂，可能仍大于 maxSize，再按比例缩一次
                        if (maxSize != null && maxSize > 0 &&
                            maxOf(bitmap.width, bitmap.height) > maxSize
                        ) {
                            val scale = maxSize.toFloat() / maxOf(bitmap.width, bitmap.height)
                            val tw = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                            val th = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                            val scaled = Bitmap.createScaledBitmap(bitmap, tw, th, true)
                            if (scaled !== bitmap) bitmap.recycle()
                            bitmap = scaled
                        }
                        if (mutable && !bitmap.isMutable) {
                            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                            if (copy != null) {
                                bitmap.recycle()
                                bitmap = copy
                            }
                        }
                        bitmap = BitmapLoader.applyOrientation(bitmap, decoded.orientation, mutable)
                        val info = RawInfo(
                            kind = kind.label,
                            rawWidth = decoded.rawWidth,
                            rawHeight = decoded.rawHeight,
                            previewWidth = bitmap.width,
                            previewHeight = bitmap.height,
                            nativeDecode = true
                        )
                        return@withContext RawLoaded(
                            bitmap = bitmap,
                            exif = mergeExif(metadata, ExifInfo(orientation = ExifInterface.ORIENTATION_NORMAL)),
                            info = info
                        )
                    }
                }

                val spans = runCatching { RawContainer.findJpegCandidates(mapped) }
                    .getOrElse { emptyList() }

                for (span in spans) {
                    val bytes = RawContainer.copyBytes(mapped, span.offset, span.length)
                    val decoded = decodeJpeg(bytes, span.width, span.height, maxSize, mutable)
                        ?: continue
                    val embedded = ExifReader.readFromBytes(bytes)
                    val orientation = if (embedded.hasAnyMetadata()) {
                        embedded.orientation
                    } else {
                        metadata.orientation
                    }
                    val rotated = BitmapLoader.applyOrientation(decoded, orientation, mutable)
                    val info = RawInfo(
                        kind = kind.label,
                        rawWidth = metadata.rawWidth,
                        rawHeight = metadata.rawHeight,
                        previewWidth = rotated.width,
                        previewHeight = rotated.height
                    )
                    return@withContext RawLoaded(
                        bitmap = rotated,
                        exif = mergeExif(metadata, embedded),
                        info = info
                    )
                }
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } catch (e: RuntimeException) {
            null
        } finally {
            temp?.delete()
        }
    }

    /**
     * 优先用 LibRaw 原生解码 RAW（JNI）。预览走半尺寸（长边仍为内嵌预览的数倍以上），
     * 导出走传感器全分辨率；全尺寸失败（通常为内存不足）时自动退回半尺寸并标记 downscaled。
     */
    private fun decodeNative(
        temp: File,
        maxSize: Int?,
        mutable: Boolean,
        kind: RawContainer.Kind,
        metadata: RawContainer.Metadata
    ): RawLoaded? {
        if (!NativeRaw.isAvailable()) return null
        val preview = maxSize != null && maxSize > 0
        val path = temp.absolutePath

        var decoded = runCatching { NativeRaw.decode(path, halfSize = preview) }.getOrNull()
        if (decoded == null && !preview) {
            // 全尺寸失败（24MP 以上在部分机型可能内存不足）：退回半尺寸
            decoded = runCatching { NativeRaw.decode(path, halfSize = true) }.getOrNull()
        }
        if (decoded == null) return null

        var bitmap = decoded.bitmap
        if (preview) {
            val longest = maxOf(bitmap.width, bitmap.height)
            if (longest > maxSize!!) {
                val scale = maxSize.toFloat() / longest
                val tw = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                val th = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bitmap, tw, th, true)
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
            }
        }
        if (mutable && !bitmap.isMutable) {
            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            if (copy != null) {
                bitmap.recycle()
                bitmap = copy
            }
        }
        // LibRaw 已按相机方向自动旋正（user_flip = -1），这里方向直接视为 NORMAL
        val wbKelvin = decoded.camMul?.let { mul ->
            if (mul.size >= 3) ColorTemperature.fromGains(mul[0], mul[1], mul[2]) else null
        }
        val info = RawInfo(
            kind = kind.label,
            rawWidth = decoded.rawWidth,
            rawHeight = decoded.rawHeight,
            previewWidth = bitmap.width,
            previewHeight = bitmap.height,
            nativeDecode = true,
            downscaled = !preview && decoded.halfSize,
            wbKelvin = wbKelvin
        )
        return RawLoaded(
            bitmap = bitmap,
            exif = mergeExif(metadata, ExifInfo(orientation = ExifInterface.ORIENTATION_NORMAL)),
            info = info
        )
    }

    /** 用 SOF 里的尺寸算采样率，解码出 JPEG 预览字节 */
    private fun decodeJpeg(
        bytes: ByteArray,
        width: Int,
        height: Int,
        maxSize: Int?,
        mutable: Boolean
    ): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = BitmapLoader.calculateInSampleSize(width, height, maxSize)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = mutable
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        if (mutable && !raw.isMutable) {
            val copy = raw.copy(Bitmap.Config.ARGB_8888, true)
            if (copy != null) {
                raw.recycle()
                return copy
            }
        }
        return raw
    }

    /**
     * 合并 RAW 容器元数据（优先）与内嵌预览 JPEG 的 EXIF（补齐镜头 / ISO 等）。
     * 返回的 [ExifInfo.orientation] 统一为 NORMAL：位图在加载时已经旋正。
     */
    private fun mergeExif(metadata: RawContainer.Metadata, embedded: ExifInfo): ExifInfo =
        ExifInfo(
            make = metadata.make ?: embedded.make,
            model = metadata.model ?: embedded.model,
            lens = metadata.lens ?: embedded.lens,
            fNumber = metadata.fNumber ?: embedded.fNumber,
            exposureTime = metadata.exposureTime ?: embedded.exposureTime,
            iso = metadata.iso ?: embedded.iso,
            focalLength = metadata.focalLength ?: embedded.focalLength,
            dateTime = metadata.dateTime ?: embedded.dateTime,
            orientation = ExifInterface.ORIENTATION_NORMAL
        )

    /** 内嵌 JPEG 是否真的带 EXIF（只有 Orientation 不算） */
    private fun ExifInfo.hasAnyMetadata(): Boolean =
        make != null || model != null || lens != null || dateTime != null ||
            fNumber != null || exposureTime != null || iso != null

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()
}
