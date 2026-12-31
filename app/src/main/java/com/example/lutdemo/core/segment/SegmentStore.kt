package com.example.lutdemo.core.segment

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * 端侧分割结果的灰度掩码存取（应用私有目录 PNG）。
 *
 * 用 256×256 灰度图表达「该像素属于目标类别的权重」，蒙版应用器按归一化坐标采样，
 * 因此预览与全尺寸导出天然一致；PNG 无损、可随工程文件一起备份（跨设备需重新生成）。
 */
object SegmentStore {

    const val MASK_SIZE = 256

    data class Grayscale(val width: Int, val height: Int, val weights: FloatArray)

    /** 保存 Float 权重为 8bit 灰度 PNG，返回可写入 [com.example.lutdemo.core.params.MaskRange] 的路径 */
    fun save(dir: File, name: String, weights: FloatArray, width: Int, height: Int): String {
        dir.mkdirs()
        val file = File(dir, name)
        val pixels = IntArray(width * height) { i ->
            val v = (weights.getOrElse(i) { 0f }.coerceIn(0f, 1f) * 255f).toInt()
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file.absolutePath
    }

    fun load(path: String): Grayscale? = runCatching {
        if (path.isBlank() || !File(path).isFile) return null
        val bitmap = BitmapFactory.decodeFile(path) ?: return null
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) { bitmap.recycle(); return null }
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        bitmap.recycle()
        val weights = FloatArray(w * h) { i -> ((pixels[i] shr 16) and 0xFF) / 255f }
        Grayscale(w, h, weights)
    }.getOrNull()

    /** 按当前图像尺寸采样分割权重（最近邻，掩码本身已平滑） */
    fun sample(mask: Grayscale?, x: Int, y: Int, width: Int, height: Int): Float {
        if (mask == null || width <= 0 || height <= 0) return 0f
        val mx = (x.toLong() * mask.width / width).toInt().coerceIn(0, mask.width - 1)
        val my = (y.toLong() * mask.height / height).toInt().coerceIn(0, mask.height - 1)
        return mask.weights[my * mask.width + mx]
    }
}
