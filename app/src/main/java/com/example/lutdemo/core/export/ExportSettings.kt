package com.example.lutdemo.core.export

import com.example.lutdemo.core.ExifInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 一次导出的全部选项（导出对话框 / 批量导出共用）。
 *
 * @param longEdge 长边上限：0 表示原尺寸；2048 / 4096 等会等比缩小
 * @param fileNamePattern 文件命名模板，占位符见 [FileNameTemplate]
 * @param subFolder 相册子目录（Pictures/<subFolder>），支持多级
 * @param keepGps 是否把原图 GPS 位置写进导出文件（默认剥离，保护隐私）
 * @param jpeg444 JPEG 是否使用 4:4:4 色度（不降采样色度，边缘锐利；libjpeg-turbo 编码）
 */
data class ExportSettings(
    val format: ImageExporter.Format = ImageExporter.Format.JPEG,
    val quality: Int = 100,
    val keepExif: Boolean = true,
    val keepGps: Boolean = false,
    val longEdge: Int = 0,
    val fileNamePattern: String = "LUT_{date}_{time}",
    val subFolder: String = "LUTDemo",
    val jpeg444: Boolean = true,
    /** JPEG 是否嵌入 ICC profile（APP2 段，不重新压缩像素） */
    val embedIcc: Boolean = false,
    /** 色彩空间说明：sRGB / Display P3 */
    val colorSpace: String = "sRGB",
    /** 版权 / 作者（写入 XMP-IPTC 的 dc:rights / dc:creator） */
    val copyright: String = ""
)

/**
 * 导出文件名模板解析（纯 JVM 可单测）。
 *
 * 占位符：{name} 原文件名（不含后缀） {date} yyyyMMdd {time} HHmmss {datetime} yyyyMMdd_HHmmss
 * {make} 品牌 {model} 机型 {lens} 镜头 {width} {height} 像素尺寸 {iso} {aperture} {shutter}
 * {seq} 序号（批量导出时 1 起，单张为空）
 */
object FileNameTemplate {

    const val DEFAULT_PATTERN = "LUT_{date}_{time}"

    fun resolve(
        pattern: String,
        exif: ExifInfo?,
        sourceName: String?,
        width: Int,
        height: Int,
        now: Long = System.currentTimeMillis(),
        seq: Int = 0
    ): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
        val time = SimpleDateFormat("HHmmss", Locale.US).format(Date(now))
        val baseName = sourceName?.substringBeforeLast('.')?.trim().orEmpty()
        val raw = pattern.ifBlank { DEFAULT_PATTERN }
            .replace("{name}", baseName)
            .replace("{date}", date)
            .replace("{time}", time)
            .replace("{datetime}", "${date}_$time")
            .replace("{make}", exif?.make.orEmpty())
            .replace("{model}", exif?.model.orEmpty())
            .replace("{lens}", exif?.lens.orEmpty())
            .replace("{width}", width.toString())
            .replace("{height}", height.toString())
            .replace("{iso}", exif?.iso?.toString() ?: "")
            .replace("{aperture}", exif?.fNumber?.let { "f" + trim(it) } ?: "")
            .replace("{shutter}", exif?.shutterText.orEmpty())
            .replace("{seq}", if (seq > 0) String.format(Locale.US, "%03d", seq) else "")
        val safe = sanitizeFileName(raw)
        return safe.ifEmpty { "LUT_${date}_$time" }
    }

    /** 去掉文件系统非法字符 / 控制字符，压缩空格，限制长度 */
    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .map { ch -> if (ch.code < 32 || ch in "\\/:*?\"<>|") ' ' else ch }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("^[. ]+"), "")
            .trim()
            .trimEnd('.', ' ')
        return cleaned.take(120)
    }

    /** 规范化相册子目录：逐级清理非法字符，去掉 . 和 ..，空目录回退到 LUTDemo */
    fun sanitizeSubFolder(raw: String): String {
        val segments = raw.split('/', '\\')
            .map { it.map { ch -> if (ch.code < 32 || ch in "\\:*?\"<>|") '_' else ch }.joinToString("").trim().trim('.') }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
        val joined = segments.joinToString("/")
        return if (joined.isEmpty()) "LUTDemo" else joined.take(80)
    }

    private fun trim(v: Double): String = if (v == v.toInt().toDouble()) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
}
