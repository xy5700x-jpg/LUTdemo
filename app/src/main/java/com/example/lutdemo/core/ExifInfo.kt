package com.example.lutdemo.core

import androidx.exifinterface.media.ExifInterface
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 一张照片的 EXIF 摘要信息。
 *
 * 只保留本模块关心的字段；所有字段都可能为 null（拍摄参数经常缺失），
 * 调用方（尤其是水印模板）必须能容忍 null。
 */
data class ExifInfo(
    val make: String? = null,
    val model: String? = null,
    val lens: String? = null,
    /** 光圈 F 值，例如 1.8 */
    val fNumber: Double? = null,
    /** 快门时间，单位秒，例如 0.01 表示 1/100s */
    val exposureTime: Double? = null,
    val iso: Int? = null,
    /** 物理焦距，单位 mm */
    val focalLength: Double? = null,
    /** 原始拍摄时间字符串，例如 "2024:05:01 12:30:00" */
    val dateTime: String? = null,
    /** EXIF 方向常量，取值与 [ExifInterface.ORIENTATION_*] 一致 */
    val orientation: Int = ExifInterface.ORIENTATION_NORMAL
) {
    /** "f/1.8" 形式的光圈文本，缺失时为 null */
    val apertureText: String?
        get() = fNumber?.takeIf { it > 0.0 }?.let { "f/" + trimNumber(it) }

    /** "1/100s" 或 "2.5s" 形式的快门文本，缺失时为 null */
    val shutterText: String?
        get() = exposureTime?.takeIf { it > 0.0 }?.let { t ->
            if (t >= 1.0) {
                trimNumber(t) + "s"
            } else {
                "1/" + (1.0 / t).roundToInt() + "s"
            }
        }

    /** "ISO100" 形式的感光度文本 */
    val isoText: String?
        get() = iso?.takeIf { it > 0 }?.let { "ISO$it" }

    /** "35mm" 形式的焦距文本 */
    val focalText: String?
        get() = focalLength?.takeIf { it > 0.0 }?.let { it.roundToInt().toString() + "mm" }

    /** "2024-05-01 12:30" 形式的拍摄时间文本 */
    val dateTimeText: String?
        get() = dateTime?.takeIf { it.isNotBlank() }?.let { raw ->
            // EXIF 格式固定为 yyyy:MM:dd HH:mm:ss，这里只替换日期里的冒号
            if (raw.length >= 16) {
                raw.substring(0, 10).replace(':', '-') + raw.substring(10, 16)
            } else {
                raw
            }
        }

    companion object {
        /** 缺省值：没有 EXIF 时使用 */
        val EMPTY = ExifInfo()

        /** 把 1.8000001 这种浮点噪声格式化成 1.8 / 8 这种可读文本 */
        private fun trimNumber(value: Double): String {
            val rounded = value.roundToInt()
            return if (kotlin.math.abs(value - rounded) < 0.05) {
                rounded.toString()
            } else {
                String.format(Locale.US, "%.1f", value)
            }
        }
    }
}
