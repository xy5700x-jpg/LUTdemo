package com.example.lutdemo.core.adjust

import android.graphics.Bitmap
import com.example.lutdemo.core.params.LocalMask
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 局部模糊 / 马赛克蒙版：复用 [LocalMask] 的区域（线性渐变 / 径向 / 画笔 / 擦除 / 密度），
 * 按权重把「模糊版」或「马赛克版」混合回原图。
 *
 * - 模糊：三次可分离盒式模糊近似高斯（O(n)，大半径也不慢），半径按短边百分比换算，预览与导出一致
 * - 马赛克：块大小同样按短边百分比换算，每块取块内平均色
 *
 * 典型用途：移轴（线性渐变 + 模糊）、背景虚化（径向 + 反向 + 模糊）、隐私打码（画笔 + 马赛克）。
 */
object MaskBlurEffect {

    fun hasSpatialMasks(masks: List<LocalMask>): Boolean = masks.any { it.hasSpatialEffect }

    /** 就地处理位图（ARGB_8888） */
    fun apply(bitmap: Bitmap, masks: List<LocalMask>) {
        if (!hasSpatialMasks(masks)) return
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return
        val src = IntArray(width * height)
        bitmap.getPixels(src, 0, width, 0, 0, width, height)
        var pixels = src
        for (mask in masks) {
            if (!mask.hasSpatialEffect) continue
            pixels = applyMask(pixels, width, height, mask)
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    }

    /** 纯数组版本：对单个蒙版应用空间效果，返回新数组 */
    fun applyMask(src: IntArray, width: Int, height: Int, mask: LocalMask): IntArray {
        if (width <= 0 || height <= 0 || src.size < width * height) return src.copyOf()
        val blur = mask.adjustments.blur.coerceIn(0f, 100f)
        val mosaic = mask.adjustments.mosaic.coerceIn(0f, 100f)
        if (blur <= 0f && mosaic <= 0f) return src.copyOf()
        val shortSide = min(width, height).toFloat()

        var effect: IntArray? = null
        if (blur > 0f) {
            val radius = max(1, (shortSide * blur / 100f * 0.02f).roundToInt())
            effect = boxBlur(src, width, height, radius, 3)
        }
        if (mosaic > 0f) {
            val block = max(2, (shortSide * mosaic / 100f * 0.03f).roundToInt())
            val mosaicPixels = mosaic(src, width, height, block)
            effect = if (effect == null) mosaicPixels else mosaic(effect, width, height, block)
        }
        val fx = effect ?: return src.copyOf()

        val out = src.copyOf()
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val w = MaskMath.weight(mask, x, y, width, height)
                if (w <= 0.001f) continue
                val s = src[row + x]
                val e = fx[row + x]
                val r = mix((s shr 16) and 0xFF, (e shr 16) and 0xFF, w)
                val g = mix((s shr 8) and 0xFF, (e shr 8) and 0xFF, w)
                val b = mix(s and 0xFF, e and 0xFF, w)
                out[row + x] = (s and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun mix(a: Int, b: Int, w: Float): Int = (a + (b - a) * w + 0.5f).toInt().coerceIn(0, 255)

    /** 可分离盒式模糊，重复 [passes] 次近似高斯 */
    private fun boxBlur(src: IntArray, width: Int, height: Int, radius: Int, passes: Int): IntArray {
        var current = src.copyOf()
        val temp = IntArray(src.size)
        repeat(passes.coerceAtLeast(1)) {
            blurHorizontal(current, temp, width, height, radius)
            blurVertical(temp, current, width, height, radius)
        }
        return current
    }

    private fun blurHorizontal(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
        val window = radius * 2 + 1
        for (y in 0 until height) {
            val base = y * width
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -radius..radius) {
                val c = src[base + k.coerceIn(0, width - 1)]
                sr += (c shr 16) and 0xFF
                sg += (c shr 8) and 0xFF
                sb += c and 0xFF
            }
            for (x in 0 until width) {
                val a = src[base + x] and 0xFF000000.toInt()
                dst[base + x] = a or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)
                val addX = (x + radius + 1).coerceAtMost(width - 1)
                val remX = (x - radius).coerceAtLeast(0)
                val ca = src[base + addX]
                val cr = src[base + remX]
                sr += ((ca shr 16) and 0xFF) - ((cr shr 16) and 0xFF)
                sg += ((ca shr 8) and 0xFF) - ((cr shr 8) and 0xFF)
                sb += (ca and 0xFF) - (cr and 0xFF)
            }
        }
    }

    private fun blurVertical(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
        val window = radius * 2 + 1
        for (x in 0 until width) {
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -radius..radius) {
                val c = src[k.coerceIn(0, height - 1) * width + x]
                sr += (c shr 16) and 0xFF
                sg += (c shr 8) and 0xFF
                sb += c and 0xFF
            }
            for (y in 0 until height) {
                val a = src[y * width + x] and 0xFF000000.toInt()
                dst[y * width + x] = a or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)
                val addY = (y + radius + 1).coerceAtMost(height - 1)
                val remY = (y - radius).coerceAtLeast(0)
                val ca = src[addY * width + x]
                val cr = src[remY * width + x]
                sr += ((ca shr 16) and 0xFF) - ((cr shr 16) and 0xFF)
                sg += ((ca shr 8) and 0xFF) - ((cr shr 8) and 0xFF)
                sb += (ca and 0xFF) - (cr and 0xFF)
            }
        }
    }

    /** 马赛克：每个 block×block 用块内平均色替换（网格对齐全图，预览与导出成比例） */
    private fun mosaic(src: IntArray, width: Int, height: Int, block: Int): IntArray {
        val out = IntArray(src.size)
        var by = 0
        while (by < height) {
            val yEnd = min(height, by + block)
            var bx = 0
            while (bx < width) {
                val xEnd = min(width, bx + block)
                var sr = 0L
                var sg = 0L
                var sb = 0L
                var n = 0
                for (y in by until yEnd) {
                    val base = y * width
                    for (x in bx until xEnd) {
                        val c = src[base + x]
                        sr += (c shr 16) and 0xFF
                        sg += (c shr 8) and 0xFF
                        sb += c and 0xFF
                        n++
                    }
                }
                if (n > 0) {
                    val a = src[by * width + bx] and 0xFF000000.toInt()
                    val color = a or (((sr / n).toInt()) shl 16) or (((sg / n).toInt()) shl 8) or ((sb / n).toInt())
                    for (y in by until yEnd) {
                        val base = y * width
                        for (x in bx until xEnd) out[base + x] = color
                    }
                }
                bx = xEnd
            }
            by = yEnd
        }
        return out
    }
}
