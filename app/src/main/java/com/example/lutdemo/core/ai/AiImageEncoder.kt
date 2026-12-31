package com.example.lutdemo.core.ai

import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream

/**
 * 给 AI「看」的预览图编码，以及离线统计的像素取样。
 *
 * 关键：这张压缩预览**只用于让模型理解画面**，模型只回参数 JSON，
 * 真正出图仍由本机全分辨率浮点管线完成，因此这里压小不会损失成片画质，
 * 也不会把原图 / RAW 数据上传到任何地方（除非用户主动配置云端端点）。
 */
object AiImageEncoder {

    private const val MAX_SIDE = 1024
    private const val QUALITY = 92

    /** 缩到长边 1024 的 JPEG → base64（NO_WRAP） */
    fun encodePreview(bitmap: Bitmap): String {
        val scale = MAX_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height)
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val bytes = ByteArrayOutputStream().use { out ->
            target.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            out.toByteArray()
        }
        if (target !== bitmap) target.recycle()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    /**
     * 离线统计：先缩到长边 256，再取 ARGB 像素交给纯 Kotlin 统计器。
     * 缩图只为省内存，统计的是相对分布，结果稳定可复现。
     */
    fun stats(bitmap: Bitmap): AiImageStats {
        val maxSide = 256
        val scale = maxSide.toFloat() / maxOf(bitmap.width, bitmap.height)
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val w = small.width
        val h = small.height
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        return LocalSceneAdvisor.stats(pixels, w, h, 1)
    }
}
