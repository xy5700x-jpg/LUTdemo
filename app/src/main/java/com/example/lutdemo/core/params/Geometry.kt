package com.example.lutdemo.core.params

import kotlinx.serialization.Serializable

/**
 * 几何变换：90° 步进旋转 + 水平/垂直翻转。
 *
 * 非破坏性：只在渲染（预览 / 导出）时应用，原图文件不做任何修改。
 * 旋转角度始终保存为 0 / 90 / 180 / 270（顺时针）。
 */
@Serializable
data class Geometry(
    /** 顺时针旋转角度：0 / 90 / 180 / 270 */
    val rotation: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false
) {
    val isIdentity: Boolean
        get() = rotation % 360 == 0 && !flipHorizontal && !flipVertical

    /** 归一化到 0 / 90 / 180 / 270 */
    fun normalized(): Geometry = copy(rotation = ((rotation % 360) + 360) % 360)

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
