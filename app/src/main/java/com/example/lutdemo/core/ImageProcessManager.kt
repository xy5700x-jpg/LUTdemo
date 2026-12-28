package com.example.lutdemo.core

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.example.lutdemo.core.adjust.ColorGrader
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.core.lut.CubeLut
import com.example.lutdemo.core.lut.CubeLutParser
import com.example.lutdemo.core.lut.LutProcessor
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.watermark.WatermarkRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * 图像处理总管：对 UI 暴露「加载 / 导入 LUT / 渲染 / 导出」四个动作，
 * 内部把位图解码、LUT 映射、调色、水印串成一条管线。
 *
 * 所有耗时操作都在内部切换到 IO / Default 线程，调用方（ViewModel）可直接在
 * 主线程 suspend 调用，不会卡 UI。
 *
 * 管线顺序：解码(含旋正) → 3D LUT(按强度混合) → 基础调色 → 文字水印 → 编码保存。
 */
class ImageProcessManager(private val context: Context) {

    companion object {
        /** 预览图长边上限：足够看清效果，又能保证滑块实时性 */
        const val PREVIEW_MAX_SIZE = 1440

        /** 导出图长边上限：避免超大图 OOM（4000 万像素级的图会被降采样） */
        const val EXPORT_MAX_SIZE = 4096
    }

    /** 加载结果：编辑用的预览位图 + EXIF */
    data class LoadedImage(val bitmap: Bitmap, val exif: ExifInfo)

    /** 导入结果：LUT 已落盘到私有目录，后续只依赖 [path] */
    data class ImportedLut(val path: String, val name: String, val lut: CubeLut)

    /** 已解析 LUT 缓存，key 为绝对路径 */
    private val lutCache = ConcurrentHashMap<String, CubeLut>()

    /**
     * 加载图片用于编辑：解码到预览尺寸并按 EXIF 方向旋正，同时读取拍摄参数。
     *
     * @throws IOException 无法解码时抛出
     */
    suspend fun loadForEditing(uri: Uri): LoadedImage = withContext(Dispatchers.IO) {
        val exif = ExifReader.read(context, uri)
        val bitmap = BitmapLoader.decode(context.contentResolver, uri, PREVIEW_MAX_SIZE)
            ?: throw IOException("无法解码该图片（仅支持 JPG / PNG）")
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
     * 从 assets 导入内置示例 LUT（方便没有 LUT 文件时快速验证链路）。
     *
     * @param assetName 例如 "luts/sample_warm.cube"
     */
    suspend fun importLutFromAssets(assetName: String): ImportedLut = withContext(Dispatchers.IO) {
        val target = File(lutDir(), File(assetName).name)
        context.assets.open(assetName).use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        val lut = CubeLutParser.parse(target)
        lutCache[target.absolutePath] = lut
        ImportedLut(target.absolutePath, target.name, lut)
    }

    /**
     * 渲染预览：返回一张新的位图，不修改传入的 [source]。
     *
     * @param source 原图（通常是预览尺寸）
     */
    suspend fun renderPreview(
        source: Bitmap,
        params: EditParams,
        exif: ExifInfo?
    ): Bitmap = withContext(Dispatchers.Default) {
        val work = source.copy(Bitmap.Config.ARGB_8888, true)
            ?: throw IOException("无法复制位图")
        processInPlace(work, params, exif)
        work
    }

    /**
     * 导出全尺寸图片到系统相册。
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
        val source = withContext(Dispatchers.IO) {
            BitmapLoader.decode(
                resolver = context.contentResolver,
                uri = sourceUri,
                maxSize = EXPORT_MAX_SIZE,
                mutable = true
            )
        } ?: throw IOException("无法解码原图")

        try {
            withContext(Dispatchers.Default) { processInPlace(source, params, exif) }
            return withContext(Dispatchers.IO) {
                ImageExporter.save(
                    context = context,
                    bitmap = source,
                    format = format,
                    quality = quality,
                    exifSource = sourceUri,
                    keepExif = keepExif
                )
            }
        } finally {
            source.recycle()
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
     * 原地处理一张位图：LUT → 调色 → 水印。
     *
     * 之所以要求位图可变（mutable = true），是为了复用同一块内存，减少大图峰值占用。
     */
    private fun processInPlace(bitmap: Bitmap, params: EditParams, exif: ExifInfo?) {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        // 1) 3D LUT（含强度混合）
        val lut = params.lutPath?.let { lutOf(it) }
        if (lut != null && params.lutStrength > 0f) {
            LutProcessor.mapPixels(pixels, lut, params.lutStrength)
        }

        // 2) 基础调色
        ColorGrader.apply(pixels, width, height, params.adjustments)

        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)

        // 3) 文字水印（画在调色后的图上）
        WatermarkRenderer.render(bitmap, params.watermark, exif)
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
