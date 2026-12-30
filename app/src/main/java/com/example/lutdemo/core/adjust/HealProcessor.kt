package com.example.lutdemo.core.adjust

import android.graphics.Bitmap
import com.example.lutdemo.core.params.HealSpot
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 修复笔（本地污点修复 / 克隆图章）。
 *
 * 每个 [HealSpot] 把源位置附近的像素羽化拷贝到目标位置，用于去掉传感器灰尘、
 * 小杂点、路人等。完全本地、确定性，可序列化进预设。
 *
 * 注意：坐标基于「几何变换之前」的源图（归一化 0..1），
 * 因此裁剪 / 旋转之后修复位置依然正确。
 */
object HealProcessor {

    /** 纯数组版本（单元测试与位图路径共用） */
    fun apply(pixels: IntArray, width: Int, height: Int, spots: List<HealSpot>) {
        if (width <= 0 || height <= 0 || spots.isEmpty()) return
        if (pixels.size < width * height) return
        val shortSide = min(width, height).toFloat()

        for (spot in spots) {
            val strength = spot.strength.coerceIn(0f, 1f)
            if (strength <= 0f) continue
            val radius = (spot.radiusPercent.coerceIn(0.2f, 20f) / 100f) * shortSide
            if (radius < 0.5f) continue
            val feather = spot.feather.coerceIn(0.05f, 1f)

            val centerX = spot.u * width
            val centerY = spot.v * height
            val dx = ((spot.sourceU - spot.u) * width)
            val dy = ((spot.sourceV - spot.v) * height)

            val left = (centerX - radius).toInt().coerceAtLeast(0)
            val top = (centerY - radius).toInt().coerceAtLeast(0)
            val right = (centerX + radius).toInt().coerceAtMost(width - 1)
            val bottom = (centerY + radius).toInt().coerceAtMost(height - 1)
            if (right < left || bottom < top) continue

            val rw = right - left + 1
            val rh = bottom - top + 1
            // 先把源区域整块拷出来，避免目标与源重叠时出现「自己污染自己」
            val sourcePatch = IntArray(rw * rh)
            for (y in 0 until rh) {
                val sy = (top + y + dy.toInt()).coerceIn(0, height - 1)
                for (x in 0 until rw) {
                    val sx = (left + x + dx.toInt()).coerceIn(0, width - 1)
                    sourcePatch[y * rw + x] = pixels[sy * width + sx]
                }
            }

            val inner = 1f - feather
            for (y in 0 until rh) {
                val py = (top + y + 0.5f) - centerY
                for (x in 0 until rw) {
                    val px = (left + x + 0.5f) - centerX
                    val d = sqrt(px * px + py * py) / radius
                    if (d >= 1f) continue
                    val w = if (d <= inner) 1f else {
                        val t = ((1f - d) / (1f - inner)).coerceIn(0f, 1f)
                        t * t * (3f - 2f * t)
                    } * strength
                    if (w <= 0.001f) continue
                    val destIndex = (top + y) * width + (left + x)
                    val dst = pixels[destIndex]
                    val src = sourcePatch[y * rw + x]
                    val nr = ((dst shr 16 and 0xFF) * (1f - w) + (src shr 16 and 0xFF) * w + 0.5f).toInt()
                    val ng = ((dst shr 8 and 0xFF) * (1f - w) + (src shr 8 and 0xFF) * w + 0.5f).toInt()
                    val nb = ((dst and 0xFF) * (1f - w) + (src and 0xFF) * w + 0.5f).toInt()
                    pixels[destIndex] = (dst and 0xFF000000.toInt()) or
                        ((nr and 0xFF) shl 16) or ((ng and 0xFF) shl 8) or (nb and 0xFF)
                }
            }
        }
    }

    /** 位图版本：只读写每个修复点附近的小块，大图也不会额外拷贝整张像素 */
    fun apply(bitmap: Bitmap, spots: List<HealSpot>) {
        if (spots.isEmpty() || bitmap.width <= 0 || bitmap.height <= 0) return
        val target = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true) ?: return
        val width = target.width
        val height = target.height
        val shortSide = min(width, height).toFloat()

        for (spot in spots) {
            val strength = spot.strength.coerceIn(0f, 1f)
            if (strength <= 0f) continue
            val radius = (spot.radiusPercent.coerceIn(0.2f, 20f) / 100f) * shortSide
            if (radius < 0.5f) continue
            val feather = spot.feather.coerceIn(0.05f, 1f)

            val centerX = spot.u * width
            val centerY = spot.v * height
            val left = (centerX - radius).toInt().coerceAtLeast(0)
            val top = (centerY - radius).toInt().coerceAtLeast(0)
            val right = (centerX + radius).toInt().coerceAtMost(width - 1)
            val bottom = (centerY + radius).toInt().coerceAtMost(height - 1)
            if (right < left || bottom < top) continue
            val rw = right - left + 1
            val rh = bottom - top + 1
            // 取样偏移夹到合法范围，保证源矩形不越界
            val dx = ((spot.sourceU - spot.u) * width).toInt().coerceIn(-left, width - left - rw)
            val dy = ((spot.sourceV - spot.v) * height).toInt().coerceIn(-top, height - top - rh)
            val dest = IntArray(rw * rh)
            val source = IntArray(rw * rh)
            target.getPixels(dest, 0, rw, left, top, rw, rh)
            // 源矩形与目标矩形同尺寸，偏移 (dx, dy)
            target.getPixels(source, 0, rw, left + dx, top + dy, rw, rh)

            val inner = 1f - feather
            for (y in 0 until rh) {
                val py = (top + y + 0.5f) - centerY
                for (x in 0 until rw) {
                    val px = (left + x + 0.5f) - centerX
                    val d = sqrt(px * px + py * py) / radius
                    if (d >= 1f) continue
                    val w = if (d <= inner) 1f else {
                        val t = ((1f - d) / (1f - inner)).coerceIn(0f, 1f)
                        t * t * (3f - 2f * t)
                    } * strength
                    if (w <= 0.001f) continue
                    val idx = y * rw + x
                    val dst = dest[idx]
                    val src = source[idx]
                    val nr = ((dst shr 16 and 0xFF) * (1f - w) + (src shr 16 and 0xFF) * w + 0.5f).toInt()
                    val ng = ((dst shr 8 and 0xFF) * (1f - w) + (src shr 8 and 0xFF) * w + 0.5f).toInt()
                    val nb = ((dst and 0xFF) * (1f - w) + (src and 0xFF) * w + 0.5f).toInt()
                    dest[idx] = (dst and 0xFF000000.toInt()) or
                        ((nr and 0xFF) shl 16) or ((ng and 0xFF) shl 8) or (nb and 0xFF)
                }
            }
            target.setPixels(dest, 0, rw, left, top, rw, rh)
        }
    }
}
