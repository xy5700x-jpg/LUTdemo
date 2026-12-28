package com.example.lutdemo.core.watermark

import com.example.lutdemo.core.ExifInfo
import java.util.Locale

/**
 * EXIF 文字水印模板渲染。
 *
 * 模板用 `|` 分段，用 `{字段}` 占位。渲染规则：
 * 1. 某一段里的占位符 **全部** 为空 → 整段丢弃（例如 EXIF 里没有 ISO，则不会出现 "ISO" 字样）
 * 2. 段内部分占位符缺失 → 只丢该占位符，其余保留
 * 3. 未知占位符原样保留，方便发现拼写错误
 * 4. 全空时返回空串，调用方据此不绘制水印
 *
 * 支持的占位符：[SUPPORTED_KEYS]
 */
object ExifWatermarkFormatter {

    /** 默认模板，渲染结果形如 `ILCE-7C | FE 35mm F1.8 | f/1.8 1/100s ISO100` */
    const val DEFAULT_TEMPLATE = "{model} | {lens} | {aperture} {shutter} {iso}"

    /** 全部可用占位符（UI 提示用） */
    val SUPPORTED_KEYS: List<String> = listOf(
        "{model}", "{make}", "{lens}", "{aperture}", "{shutter}", "{iso}", "{focal}", "{date}"
    )

    // 注意：Android ICU 正则不支持 "\{" 转义（Java 标准库可以），
    // 这里用字符类 "[{]" / "[}]" 匹配字面花括号，保证两端引擎都能编译。
    private val PLACEHOLDER = Regex("[{]([A-Za-z0-9_]+)[}]")
    private val WHITESPACE = Regex("\\s+")

    /**
     * 按模板渲染水印文字。
     *
     * @param exif     拍摄参数，为 null 时返回空串
     * @param template 模板文本
     */
    fun format(exif: ExifInfo?, template: String): String {
        if (exif == null) return ""
        val parts = template.split('|')
            .mapNotNull { fillSegment(it, exif) }
            .filter { it.isNotEmpty() }
        return parts.joinToString(" | ")
    }

    /** 填充单段模板；整段都取不到值（或本来就是空段）时返回 null */
    private fun fillSegment(segment: String, exif: ExifInfo): String? {
        if (segment.isBlank()) return null

        var hasKnownPlaceholder = false
        var hasValue = false
        val replaced = PLACEHOLDER.replace(segment) { match ->
            val key = match.groupValues[1].lowercase(Locale.US)
            val value = valueOf(key, exif)
            if (value == null) {
                match.value // 未知占位符原样保留
            } else {
                hasKnownPlaceholder = true
                if (value.isNotEmpty()) hasValue = true
                value
            }
        }

        if (hasKnownPlaceholder && !hasValue) return null

        val cleaned = replaced.replace(WHITESPACE, " ").trim().trim('|', '-', '/').trim()
        return cleaned.ifEmpty { null }
    }

    /** 占位符 → 文本；返回 null 表示未知占位符，返回空串表示字段缺失 */
    private fun valueOf(key: String, exif: ExifInfo): String? = when (key) {
        "model" -> exif.model.orEmpty()
        "make" -> exif.make.orEmpty()
        "lens" -> exif.lens.orEmpty()
        "aperture", "fnumber", "f" -> exif.apertureText.orEmpty()
        "shutter", "exposure" -> exif.shutterText.orEmpty()
        "iso" -> exif.isoText.orEmpty()
        "focal", "focallength" -> exif.focalText.orEmpty()
        "date", "datetime" -> exif.dateTimeText.orEmpty()
        else -> null
    }
}
