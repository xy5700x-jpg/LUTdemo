package com.example.lutdemo.core.adjust

import android.graphics.Bitmap
import com.example.lutdemo.core.params.LayerMode
import com.example.lutdemo.core.params.OverlayConfig
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 图层混合：双重曝光 / 纹理素材叠加。
 *
 * 叠加图按 cover 方式缩放并居中裁切到与底图同尺寸（保持比例，不拉伸变形），
 * 再按 [LayerMode] 逐像素混合，最后按不透明度与底图插值。
 *
 * 全部是纯数组运算，JVM 单元测试直接调 [blend]。
 */
object LayerBlender {

    /** 逐通道混合公式，输入输出 0..1 */
    fun blendChannel(base: Float, over: Float, mode: LayerMode): Float = when (mode) {
        LayerMode.NORMAL -> over
        LayerMode.MULTIPLY -> base * over
        LayerMode.SCREEN -> 1f - (1f - base) * (1f - over)
        LayerMode.OVERLAY -> if (base < 0.5f) 2f * base * over else 1f - 2f * (1f - base) * (1f - over)
        LayerMode.SOFT_LIGHT -> {
            if (over <= 0.5f) {
                base - (1f - 2f * over) * base * (1f - base)
            } else {
                val d = if (base <= 0.25f) ((16f * base - 12f) * base + 4f) * base else sqrt(base)
                base + (2f * over - 1f) * (d - base)
            }
        }
        LayerMode.DARKEN -> min(base, over)
        LayerMode.LIGHTEN -> max(base, over)
    }

    /**
     * 就地混合：把 [overlay] 按模式与不透明度叠到 [base]（两者长度均 ≥ count）。
     * 两边的 alpha 不参与计算（输出保留 base 的 alpha）。
     */
    fun blend(base: IntArray, overlay: IntArray, count: Int, mode: LayerMode, opacity: Float) {
        val amount = (opacity / 100f).coerceIn(0f, 1f)
        if (amount <= 0f) return
        val n = min(count, min(base.size, overlay.size))
        for (i in 0 until n) {
            val b = base[i]
            val o = overlay[i]
            val br = ((b shr 16) and 0xFF) / 255f
            val bg = ((b shr 8) and 0xFF) / 255f
            val bb = (b and 0xFF) / 255f
            val or = ((o shr 16) and 0xFF) / 255f
            val og = ((o shr 8) and 0xFF) / 255f
            val ob = (o and 0xFF) / 255f
            val mr = blendChannel(br, or, mode)
            val mg = blendChannel(bg, og, mode)
            val mb = blendChannel(bb, ob, mode)
            val r = ((br + (mr - br) * amount) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = ((bg + (mg - bg) * amount) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val bl = ((bb + (mb - bb) * amount) * 255f + 0.5f).toInt().coerceIn(0, 255)
            base[i] = (b and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or bl
        }
    }

    /**
     * 把叠加图贴到底图上：cover 缩放 + 居中裁切 + 混合。返回底图（就地修改）。
     *
     * @param base     底图（需要可变 ARGB_8888）
     * @param overlay  叠加图
     */
    fun apply(base: Bitmap, overlay: Bitmap, mode: LayerMode, opacity: Float): Bitmap {
        val width = base.width
        val height = base.height
        if (width <= 0 || height <= 0 || overlay.width <= 0 || overlay.height <= 0) return base
        val target = if (base.isMutable) base else base.copy(Bitmap.Config.ARGB_8888, true) ?: return base
        val fitted = cover(overlay, width, height)
        try {
            val bandRows = max(1, 1_000_000 / width)
            val baseBuf = IntArray(width * bandRows)
            val overBuf = IntArray(width * bandRows)
            var y = 0
            while (y < height) {
                val rows = min(bandRows, height - y)
                val count = width * rows
                target.getPixels(baseBuf, 0, width, 0, y, width, rows)
                fitted.getPixels(overBuf, 0, width, 0, y, width, rows)
                blend(baseBuf, overBuf, count, mode, opacity)
                target.setPixels(baseBuf, 0, width, 0, y, width, rows)
                y += rows
            }
        } finally {
            if (fitted !== overlay) fitted.recycle()
        }
        return target
    }

    /** cover：等比缩放填满目标框，多出来的居中裁掉 */
    fun cover(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        if (source.width == targetWidth && source.height == targetHeight) return source
        val scale = max(targetWidth.toFloat() / source.width, targetHeight.toFloat() / source.height)
        val scaledW = max(1, (source.width * scale + 0.5f).toInt())
        val scaledH = max(1, (source.height * scale + 0.5f).toInt())
        val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
        if (scaledW == targetWidth && scaledH == targetHeight) return scaled
        val x = ((scaledW - targetWidth) / 2).coerceAtLeast(0)
        val y = ((scaledH - targetHeight) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(scaled, x, y, targetWidth, targetHeight)
        if (cropped !== scaled) scaled.recycle()
        return cropped
    }
}
