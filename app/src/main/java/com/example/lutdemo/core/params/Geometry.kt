package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable

/**
 * 裁剪框：归一化到 0..1（相对源图宽高），坐标系为「按 EXIF 旋正之后、几何变换之前」。
 *
 * 约束：0 <= left < right <= 1，0 <= top < bottom <= 1。
 */
@Serializable
data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isValid: Boolean
        get() = right - left >= 0.0099f && bottom - top >= 0.0099f &&
            left >= 0f && top >= 0f && right <= 1f && bottom <= 1f

    val isFullFrame: Boolean
        get() = left <= 0.0001f && top <= 0.0001f && right >= 0.9999f && bottom >= 0.9999f

    /** 夹到合法范围并保证宽高至少 1% */
    fun sanitized(): CropRect {
        var l = left.coerceIn(0f, 0.99f)
        var t = top.coerceIn(0f, 0.99f)
        var r = right.coerceIn(l + 0.01f, 1f)
        var b = bottom.coerceIn(t + 0.01f, 1f)
        if (r - l < 0.01f) l = (r - 0.01f).coerceAtLeast(0f)
        if (b - t < 0.01f) t = (b - 0.01f).coerceAtLeast(0f)
        if (r <= l) r = (l + 0.01f).coerceAtMost(1f)
        if (b <= t) b = (t + 0.01f).coerceAtMost(1f)
        return CropRect(l, t, r, b)
    }

    /** 以中心为基准按目标宽高比（宽/高，基于像素）调整，尽量保持面积不变 */
    fun withAspect(targetAspect: Float, imageWidth: Int, imageHeight: Int): CropRect {
        if (targetAspect <= 0f || imageWidth <= 0 || imageHeight <= 0) return sanitized()
        val cur = sanitized()
        val cx = (cur.left + cur.right) / 2f
        val cy = (cur.top + cur.bottom) / 2f
        // 归一化坐标转成像素宽高比
        val pixelW = (cur.right - cur.left) * imageWidth
        val pixelH = (cur.bottom - cur.top) * imageHeight
        val area = pixelW * pixelH
        var newPixelH = kotlin.math.sqrt(area / targetAspect)
        var newPixelW = newPixelH * targetAspect
        val maxW = imageWidth.toFloat()
        val maxH = imageHeight.toFloat()
        if (newPixelW > maxW) {
            newPixelW = maxW
            newPixelH = newPixelW / targetAspect
        }
        if (newPixelH > maxH) {
            newPixelH = maxH
            newPixelW = newPixelH * targetAspect
        }
        val halfW = newPixelW / imageWidth / 2f
        val halfH = newPixelH / imageHeight / 2f
        var l = cx - halfW
        var r = cx + halfW
        var t = cy - halfH
        var b = cy + halfH
        if (l < 0f) {
            r -= l
            l = 0f
        }
        if (r > 1f) {
            l -= (r - 1f)
            r = 1f
        }
        if (t < 0f) {
            b -= t
            t = 0f
        }
        if (b > 1f) {
            t -= (b - 1f)
            b = 1f
        }
        return CropRect(l.coerceAtLeast(0f), t.coerceAtLeast(0f), r.coerceAtMost(1f), b.coerceAtMost(1f)).sanitized()
    }
}

/**
 * 几何变换：裁剪 / 拉直 / 透视 / 90° 旋转 / 翻转。
 *
 * 非破坏性：只在渲染（预览 / 导出）时应用，原图文件不做任何修改。
 * 处理顺序：裁剪（源图归一化坐标）→ 拉直（自动放大避免黑角）→ 透视 →
 * 90° 步进旋转 → 水平 / 垂直翻转。旋转角度始终保存为 0 / 90 / 180 / 270（顺时针）。
 */
@Serializable
data class Geometry(
    /** 顺时针旋转角度：0 / 90 / 180 / 270 */
    val rotation: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    /** 裁剪框；null 表示整张 */
    val crop: CropRect? = null,
    /** 拉直角度 -45..45（正值顺时针） */
    val straighten: Float = 0f,
    /** 垂直透视矫正 -100..100（正值顶部收窄） */
    val perspectiveV: Float = 0f,
    /** 水平透视矫正 -100..100（正值左侧收窄） */
    val perspectiveH: Float = 0f
) {
    val isIdentity: Boolean
        get() = rotation % 360 == 0 && !flipHorizontal && !flipVertical &&
            (crop == null || crop.isFullFrame) &&
            straighten == 0f && perspectiveV == 0f && perspectiveH == 0f

    /** 除旋转 / 翻转之外是否还有裁剪 / 拉直 / 透视 */
    val hasCropOrWarp: Boolean
        get() = (crop != null && !crop.isFullFrame) || straighten != 0f ||
            perspectiveV != 0f || perspectiveH != 0f

    /** 归一化到 0 / 90 / 180 / 270，并清理无效裁剪 / 越界值 */
    fun normalized(): Geometry = copy(
        rotation = ((rotation % 360) + 360) % 360,
        crop = crop?.takeIf { it.isValid && !it.isFullFrame }?.sanitized(),
        straighten = straighten.coerceIn(-45f, 45f),
        perspectiveV = perspectiveV.coerceIn(-100f, 100f),
        perspectiveH = perspectiveH.coerceIn(-100f, 100f)
    )

    /** 顺时针旋转 90° */
    fun rotateClockwise(): Geometry = normalized().let {
        it.copy(rotation = (it.rotation + 90) % 360)
    }

    /** 逆时针旋转 90° */
    fun rotateCounterClockwise(): Geometry = normalized().let {
        it.copy(rotation = (it.rotation + 270) % 360)
    }

    fun toggleFlipHorizontal(): Geometry = copy(flipHorizontal = !flipHorizontal)

    fun toggleFlipVertical(): Geometry = copy(flipVertical = !flipVertical)
}
