package com.example.lutdemo.core.watermark

import com.example.lutdemo.core.ExifInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * EXIF 水印模板渲染规则测试（对应 README 第 7 节）。
 */
class ExifWatermarkFormatterTest {

    private val fullExif = ExifInfo(
        make = "SONY",
        model = "ILCE-7C",
        lens = "FE 35mm F1.8",
        fNumber = 1.8,
        exposureTime = 0.01,
        iso = 100,
        focalLength = 35.0,
        dateTime = "2024:05:01 12:30:00"
    )

    @Test
    fun rendersDefaultTemplate() {
        val text = ExifWatermarkFormatter.format(fullExif, ExifWatermarkFormatter.DEFAULT_TEMPLATE)
        assertEquals("ILCE-7C | FE 35mm F1.8 | f/1.8 1/100s ISO100", text)
    }

    @Test
    fun dropsWholeSegmentWhenAllPlaceholdersMissing() {
        val exif = fullExif.copy(iso = null)
        val text = ExifWatermarkFormatter.format(exif, "{model} | {iso} | {shutter}")
        assertEquals("ILCE-7C | 1/100s", text)
    }

    @Test
    fun keepsPartialSegment() {
        val exif = fullExif.copy(iso = null)
        val text = ExifWatermarkFormatter.format(exif, "{aperture} {shutter} {iso}")
        assertEquals("f/1.8 1/100s", text)
    }

    @Test
    fun leavesUnknownPlaceholderAsIs() {
        val text = ExifWatermarkFormatter.format(fullExif, "{model} {unknownKey}")
        assertEquals("ILCE-7C {unknownKey}", text)
    }

    @Test
    fun returnsEmptyWhenExifNull() {
        assertEquals("", ExifWatermarkFormatter.format(null, "{model}"))
    }

    @Test
    fun returnsEmptyWhenAllFieldsMissing() {
        val text = ExifWatermarkFormatter.format(ExifInfo.EMPTY, "{model} | {lens} | {iso}")
        assertEquals("", text)
    }

    @Test
    fun supportsAllDocumentedKeys() {
        val template = "{model} {make} {lens} {aperture} {shutter} {iso} {focal} {date}"
        val text = ExifWatermarkFormatter.format(fullExif, template)
        assertTrue(text.contains("ILCE-7C"))
        assertTrue(text.contains("SONY"))
        assertTrue(text.contains("FE 35mm F1.8"))
        assertTrue(text.contains("f/1.8"))
        assertTrue(text.contains("1/100s"))
        assertTrue(text.contains("ISO100"))
        assertTrue(text.contains("35mm"))
        assertTrue(text.contains("2024-05-01 12:30"))
    }

    @Test
    fun regexSurvivesReplacementCharacters() {
        // 之前 Android ICU 下 "\{" 转义会崩，这里保证花括号不会触发异常
        val text = ExifWatermarkFormatter.format(fullExif, "{model} {} { } {MODEL}")
        assertTrue(text.contains("ILCE-7C"))
    }
}
