package com.example.lutdemo.core.export

import com.example.lutdemo.core.ExifInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSettingsTest {

    private val exif = ExifInfo(
        make = "SONY",
        model = "ILCE-7M4",
        lens = "FE 35mm F1.8",
        iso = 400,
        fNumber = 1.8,
        exposureTime = 1.0 / 250.0
    )

    @Test
    fun resolvesAllPlaceholders() {
        val name = FileNameTemplate.resolve(
            pattern = "{name}_{make}_{model}_{width}x{height}_{iso}_{aperture}_{shutter}_{seq}",
            exif = exif,
            sourceName = "DSC00123.ARW",
            width = 6000,
            height = 4000,
            seq = 7
        )
        assertEquals("DSC00123_SONY_ILCE-7M4_6000x4000_400_f1.8_1 250s_007", name)
    }

    @Test
    fun seqEmptyForSingleExport() {
        val name = FileNameTemplate.resolve("{name}_{seq}", null, "a.jpg", 100, 100)
        // 单张导出序号占位符为空，尾部下划线保留是允许的（不崩即可）
        assertTrue(name.startsWith("a_"))
        assertFalse(name.contains("{"))
    }

    @Test
    fun missingExifDoesNotCrash() {
        val name = FileNameTemplate.resolve("{make}{model}{lens}{iso}{aperture}{shutter}", null, null, 1, 1)
        // 全空时回退到默认名
        assertTrue(name.isNotEmpty())
    }

    @Test
    fun sanitizeRemovesIllegalCharacters() {
        assertEquals("a b c", FileNameTemplate.sanitizeFileName("a/b\\c"))
        assertEquals("file", FileNameTemplate.sanitizeFileName("  ..file..  "))
        assertTrue(FileNameTemplate.sanitizeFileName("x".repeat(500)).length <= 120)
    }

    @Test
    fun sanitizeSubFolderDropsDotSegments() {
        assertEquals("A/B", FileNameTemplate.sanitizeSubFolder("A/../B"))
        assertEquals("LUTDemo", FileNameTemplate.sanitizeSubFolder(""))
        assertEquals("LUTDemo", FileNameTemplate.sanitizeSubFolder(".."))
        assertEquals("旅行/2026", FileNameTemplate.sanitizeSubFolder("旅行/2026"))
    }
}
