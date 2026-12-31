package com.example.lutdemo.core

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.example.lutdemo.core.adjust.ColorMatcher
import com.example.lutdemo.core.adjust.FloatColorPipeline
import com.example.lutdemo.core.adjust.HealProcessor
import com.example.lutdemo.core.adjust.SpatialEffects
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.core.lut.BuiltInLuts
import com.example.lutdemo.core.lut.CubeLut
import com.example.lutdemo.core.lut.CubeLutParser
import com.example.lutdemo.core.lut.LutProcessor
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.raw.RawInfo
import com.example.lutdemo.core.raw.RawLoader
import com.example.lutdemo.core.watermark.FrameRenderer
import com.example.lutdemo.core.watermark.WatermarkRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * 图像处理总管：对 UI 暴露「加载 / 导入 LUT / 渲染 / 导出 / 批量导出」几个动作，
 * 内部把位图解码、几何变换、LUT 映射、调色、水印串成一条管线。
 *
 * 所有耗时操作都在内部切换到 IO / Default 线程，调用方（ViewModel）可直接在
 * 主线程 suspend 调用，不会卡 UI。
 *
 * 管线顺序（色彩阶段为高精度浮点，全流程只做一次 8bit 量化）：
 * 解码(含 EXIF 旋正，全尺寸不降采样) → 几何变换 → 修复笔
 * → 3D LUT → 色调映射 → 混色/分级 → 漏光 → 颗粒 → 暗角 → 局部蒙版
 * → 空间细节 → 文字水印 → 画框 → 编码保存。
 *
 * 无损策略：未做任何编辑且导出格式与原图一致时直接复制原文件字节；
 * RAW 由 LibRaw 原生解码到传感器全分辨率渲染（DNG 有自研兜底），都失败时才用内嵌预览。
 */
class ImageProcessManager(private val context: Context) {

    companion object {
        /** 预览图长边上限：足够看清效果，又能保证滑块实时性 */
        const val PREVIEW_MAX_SIZE = 1440

        /**
         * 导出内存兜底尺寸：默认按原分辨率解码（不采样）；只有全尺寸解码抛出
         * OutOfMemoryError 时才退到这个长边重新解码，并在导出结果里标记 downscaled。
         * 取 2048 是为了让 12MP 以上的图能真正降下内存（4096 对 4032 宽的图等于没降）。
         */
        const val MEMORY_FALLBACK_MAX_SIZE = 2048

        /**
         * 兼容旧引用的导出上限（仅作为内存兜底参考）：
         * 相机常见 24MP / 48MP（长边 ≤ 8000）完全按原分辨率处理，不降采样。
         */
        const val EXPORT_MAX_SIZE = 8000

        /** 分条处理时每条的目标像素数，控制全尺寸导出的峰值内存（约 8MB/条） */
        private const val BAND_PIXELS = 2_000_000
    }

    /**
     * 加载结果：编辑用的预览位图 + EXIF。
     * 来源是 RAW 时 [rawInfo] 非空，界面据此显示 RAW 类型与原生解码 / 内嵌预览尺寸。
     */
    data class LoadedImage(
        val bitmap: Bitmap,
        val exif: ExifInfo,
        val rawInfo: RawInfo? = null
    )

    /** 导入结果：LUT 已落盘到私有目录，后续只依赖 [path] */
    data class ImportedLut(val path: String, val name: String, val lut: CubeLut)

    /** 内置风格：预设信息 + 落盘路径 + 解析结果 */
    data class BuiltInLut(val preset: BuiltInLuts.Preset, val path: String, val lut: CubeLut)

    /**
     * 加载全部内置风格 LUT（首次从 assets 复制到私有目录，之后走缓存）。
     * 单个文件损坏不会影响其它风格。
     *
     * 私目录里记录了内容版本号；[BuiltInLuts.VERSION] 变化（升级 LUT 内容或新增风格）时，
     * 会先删掉旧版内置 LUT 文件再按新资源重新复制，用户自己导入的 `.cube` 不受影响。
     */
    suspend fun loadBuiltInLuts(): List<BuiltInLut> = withContext(Dispatchers.IO) {
        val dir = lutDir()
        val versionFile = File(dir, ".catalog_version")
        val storedVersion = versionFile.takeIf { it.isFile }
            ?.let { runCatching { it.readText().trim().toIntOrNull() }.getOrNull() }
        val needRefresh = storedVersion != BuiltInLuts.VERSION

        val builtInFileNames = BuiltInLuts.ALL.map { File(it.assetPath).name }.toSet()
        if (needRefresh) {
            dir.listFiles()?.forEach { file ->
                if (file.name in builtInFileNames) file.delete()
            }
            lutCache.keys.removeAll { File(it).name in builtInFileNames }
        }

        val loaded = BuiltInLuts.ALL.mapNotNull { preset ->
            runCatching {
                val target = File(dir, File(preset.assetPath).name)
                if (!target.exists()) {
                    context.assets.open(preset.assetPath).use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                val lut = lutCache[target.absolutePath]
                    ?: CubeLutParser.parse(target).also { lutCache[target.absolutePath] = it }
                BuiltInLut(preset, target.absolutePath, lut)
            }.getOrNull()
        }
        if (needRefresh) {
            runCatching { versionFile.writeText(BuiltInLuts.VERSION.toString()) }
        }
        loaded
    }

    /**
     * 生成一张与风格画廊同尺寸的原图缩略图（「原图」卡片的预览）。
     * 没有图片时同样使用渐变色卡，保证画廊永远有图可看。
     */
    suspend fun originalThumbnail(source: Bitmap?, sizePx: Int): Bitmap =
        withContext(Dispatchers.Default) {
            if (source != null) centerSquare(source, sizePx) else gradientThumbnail(sizePx)
        }

    /**
     * 为每个 LUT 生成一张预览缩略图（同一张底图套不同 LUT，一眼看出风格差异）。
     *
     * @param source 当前图片；为 null 时用彩虹渐变卡，没选图也能预览
     */
    suspend fun lutThumbnails(
        luts: List<CubeLut>,
        sizePx: Int,
        source: Bitmap?
    ): List<Bitmap> = withContext(Dispatchers.Default) {
        val base = if (source != null) centerSquare(source, sizePx) else gradientThumbnail(sizePx)
        val width = base.width
        val height = base.height
        val template = IntArray(width * height)
        base.getPixels(template, 0, width, 0, 0, width, height)

        luts.map { lut ->
            val pixels = template.copyOf()
            LutProcessor.mapPixels(pixels, lut, 1f)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                it.setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }
    }

    /** 居中裁正方形并缩放，用于缩略图 */
    private fun centerSquare(source: Bitmap, sizePx: Int): Bitmap {
        val side = minOf(source.width, source.height)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        val crop = Bitmap.createBitmap(source, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(crop, sizePx, sizePx, true)
        if (scaled !== crop) crop.recycle()
        return scaled
    }

    /** 没有图片时用的渐变底图（左红右青、上暗下亮，能体现色偏） */
    private fun gradientThumbnail(sizePx: Int): Bitmap {
        val pixels = IntArray(sizePx * sizePx)
        val last = (sizePx - 1).coerceAtLeast(1)
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                val r = x * 255 / last
                val g = y * 255 / last
                val b = (x + y) * 255 / (last * 2)
                pixels[y * sizePx + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also {
            it.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    /** 已解析 LUT 缓存，key 为绝对路径 */
    private val lutCache = ConcurrentHashMap<String, CubeLut>()

    /**
     * 判断 Uri 是否为 RAW 文件（DNG / ARW / CR2 / CR3 / NEF / RAF / ORF / RW2 等）。
     * 供界面在用户从「导入 RAW」选文件后做校验。
     */
    suspend fun isRaw(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        RawLoader.isRaw(context.contentResolver, uri)
    }

    /**
     * 加载图片用于编辑：解码到预览尺寸并按 EXIF 方向旋正，同时读取拍摄参数。
     *
     * RAW 文件走 [RawLoader]：解析容器元数据并优先 LibRaw 原生解码（索尼 ARW 全系等）；
     * 其它格式走系统 BitmapFactory（JPG / PNG / WebP / HEIF 等）。
     *
     * @throws IOException 无法解码时抛出
     */
    suspend fun loadForEditing(uri: Uri): LoadedImage = withContext(Dispatchers.IO) {
        if (RawLoader.isRaw(context.contentResolver, uri)) {
            val raw = RawLoader.load(context.contentResolver, uri, PREVIEW_MAX_SIZE)
                ?: throw IOException("无法解析该 RAW 文件（原生解码失败且未找到可用的内嵌 JPEG 预览）")
            return@withContext LoadedImage(raw.bitmap, raw.exif, raw.info)
        }
        val exif = ExifReader.read(context, uri)
        val bitmap = BitmapLoader.decode(context.contentResolver, uri, PREVIEW_MAX_SIZE)
            ?: throw IOException("无法解码该图片（支持 JPG / PNG / WebP / RAW）")
        LoadedImage(bitmap, exif)
    }

    /**
     * 把用户选择的 `.cube` 文件复制到私有目录并解析。
     *
     * 复制的原因是 SAF 返回的 Uri 只有临时读权限，落盘后才能被预设长期引用。
     */
    suspend fun importLut(uri: Uri): ImportedLut = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "lut_${System.currentTimeMillis()}.cube"
        val target = File(lutDir(), sanitizeFileName(displayName))
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IOException("无法读取 LUT 文件")

        val lut = CubeLutParser.parse(target)
        lutCache[target.absolutePath] = lut
        ImportedLut(target.absolutePath, target.name, lut)
    }

    /**
     * 渲染预览：返回一张新的位图，不修改传入的 [source]。
     *
     * @param source 已经按当前几何参数变换好的底图（由 ViewModel 维护并缓存，
     *               避免每次拖动滑块都重复做旋转/翻转）
     */
    suspend fun renderPreview(
        source: Bitmap,
        params: EditParams,
        exif: ExifInfo?
    ): Bitmap = withContext(Dispatchers.Default) {
        val work = source.copy(Bitmap.Config.ARGB_8888, true)
            ?: throw IOException("无法复制位图")
        val result = processInPlace(work, params, exif)
        if (result !== work) work.recycle()
        result
    }

    /**
     * 导出全尺寸图片到系统相册。
     *
     * 解码全尺寸原图后，按参数应用几何变换（旋转/翻转），再走完整像素管线。
     *
     * @param sourceUri 原图 Uri（用于读取全尺寸像素，以及可选地拷贝 EXIF）
     */
    suspend fun export(
        sourceUri: Uri,
        params: EditParams,
        exif: ExifInfo?,
        format: ImageExporter.Format,
        quality: Int,
        keepExif: Boolean
    ): ImageExporter.Result {
        val resolver = context.contentResolver
        val isRaw = withContext(Dispatchers.IO) { RawLoader.isRaw(resolver, sourceUri) }

        // 完全没有任何编辑：同格式导出直接复制原始文件字节（零重新压缩、原始 EXIF/ICC 全保留）
        if (!isRaw && params.isIdentity && keepExif) {
            val sourceFormat = withContext(Dispatchers.IO) {
                ImageExporter.detectSourceFormat(resolver, sourceUri)
            }
            if (sourceFormat == format) {
                return withContext(Dispatchers.IO) {
                    ImageExporter.copyOriginal(context, sourceUri, format)
                }
            }
        }

        // 按原分辨率解码（不采样）；只有极端大图内存不足时才降级兜底
        var downscaled = false
        val decoded = withContext(Dispatchers.IO) {
            suspend fun load(maxSize: Int?): Bitmap? =
                if (isRaw) {
                    val raw = RawLoader.load(resolver, sourceUri, maxSize, mutable = true)
                    if (raw?.info?.downscaled == true) downscaled = true
                    raw?.bitmap
                } else {
                    BitmapLoader.decode(resolver, sourceUri, maxSize, mutable = true)
                }
            try {
                load(null)
            } catch (oom: OutOfMemoryError) {
                System.gc()
                downscaled = true
                load(MEMORY_FALLBACK_MAX_SIZE)
            }
        } ?: throw IOException(if (isRaw) "无法解码 RAW 数据" else "无法解码原图")

        val source = withContext(Dispatchers.Default) {
            // 修复笔基于「几何变换之前」的源图坐标，所以先在解码结果上做局部修复
            if (params.healSpots.isNotEmpty()) HealProcessor.apply(decoded, params.healSpots)
            val transformed = GeometryTransformer.transform(decoded, params.geometry, requireMutable = true)
            if (transformed !== decoded) decoded.recycle()
            transformed
        }

        var finalBitmap: Bitmap? = null
        try {
            finalBitmap = withContext(Dispatchers.Default) { processInPlace(source, params, exif) }
            val output = finalBitmap
            return withContext(Dispatchers.IO) {
                ImageExporter.save(
                    context = context,
                    bitmap = output,
                    format = format,
                    quality = quality,
                    exifSource = sourceUri,
                    keepExif = keepExif,
                    // RAW 容器读不到 EXIF，用加载时解析好的拍摄参数补齐
                    exifInfo = exif
                ).copy(downscaled = downscaled)
            }
        } finally {
            if (finalBitmap != null && finalBitmap !== source) finalBitmap.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }

    /** 读取（并缓存）指定路径的 LUT；文件损坏或不存在时返回 null */
    fun lutOf(path: String): CubeLut? {
        lutCache[path]?.let { return it }
        return runCatching { CubeLutParser.parse(File(path)) }
            .getOrNull()
            ?.also { lutCache[path] = it }
    }

    /**
     * 原地处理一张位图：LUT → 调色管线 → 水印。
     *
     * 大图按「横条」处理：每次只取 [BAND_PIXELS] 个像素到缓冲区，
     * 峰值内存 ≈ 位图本身 + 一条缓冲（约 8MB），所以 24MP 原图也不需要降采样。
     * 调色的查表在循环外只构建一次，逐条带复用。
     */
    private fun processInPlace(bitmap: Bitmap, params: EditParams, exif: ExifInfo?): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return bitmap

        val lut = params.lutPath?.let { lutOf(it) }
        // 高精度浮点管线：LUT → 色调 → 混色/分级 → 漏光 → 颗粒 → 暗角 → 蒙版，
        // 全程 0..1 浮点，只在最后做一次带抖动的 8bit 量化（无调整时 prepared 为 null，像素原样保留）
        val prepared = FloatColorPipeline.prepare(params, lut)

        val bandHeight = (BAND_PIXELS / width).coerceAtLeast(1).coerceAtMost(height)
        val pixels = IntArray(width * bandHeight)

        var y = 0
        while (y < height) {
            val rows = minOf(bandHeight, height - y)
            val count = width * rows
            bitmap.getPixels(pixels, 0, width, 0, y, width, rows)
            if (prepared != null) {
                FloatColorPipeline.applyBand(
                    pixels = pixels,
                    width = width,
                    rows = rows,
                    yOffset = y,
                    fullHeight = height,
                    prepared = prepared,
                    count = count
                )
            }
            bitmap.setPixels(pixels, 0, width, 0, y, width, rows)
            y += rows
        }

        // 4) 空间滤波：细节（锐化 / 清晰度 / 去雾 / 降噪）与胶片氛围（辉光 / 柔焦 / 色差）
        if (!SpatialEffects.isNeutral(params.detail, params.film)) {
            SpatialEffects.apply(bitmap, params.detail, params.film)
        }

        // 5) 文字水印（画在调色后的图上）
        val working = WatermarkRenderer.render(bitmap, params.watermark, exif)

        // 6) 留白画框 + EXIF 参数文字（生成新位图）
        val framed = FrameRenderer.apply(working, params.frame, exif)
        if (framed !== working) {
            if (working !== bitmap) working.recycle()
            return framed
        }
        return working
    }

    /**
     * 分析一张图片的整体色彩统计（参考图追色用）。解码到 96px 小图，速度快、内存小。
     */
    suspend fun imageStats(uri: Uri): ColorMatcher.ImageStats? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bitmap = if (RawLoader.isRaw(resolver, uri)) {
            RawLoader.load(resolver, uri, 96)?.bitmap
        } else {
            BitmapLoader.decode(resolver, uri, 96)
        } ?: return@withContext null
        try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            ColorMatcher.stats(pixels)
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * 把预设包里的 LUT 字节写入应用私有目录并解析（导入分享包用）。
     * 返回落盘后的绝对路径。
     */
    fun importLutBytes(name: String, bytes: ByteArray): String {
        val target = File(lutDir(), sanitizeFileName(name))
        target.writeBytes(bytes)
        lutCache[target.absolutePath] = CubeLutParser.parse(target)
        return target.absolutePath
    }

    /** LUT 落盘目录 */
    private fun lutDir(): File = File(context.filesDir, "luts").apply { mkdirs() }

    /** 查询 SAF 文件的显示名 */
    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    /** 只保留安全的文件名字符，避免路径穿越 */
    private fun sanitizeFileName(name: String): String {
        val cleaned = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (cleaned.endsWith(".cube", ignoreCase = true)) cleaned else "$cleaned.cube"
    }
}
