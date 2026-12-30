package com.example.lutdemo.core.params

import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import com.example.lutdemo.core.watermark.WatermarkPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预设序列化测试：新字段往返、旧版 JSON 兼容、未知字段忽略。
 */
class PresetStoreTest {

    private fun richParams(): EditParams = EditParams(
        lutPath = "/data/luts/portra_warm.cube",
        lutStrength = 0.8f,
        adjustments = Adjustments(
            brightness = 5f, exposure = 12f, contrast = 8f, highlights = -20f,
            shadows = 15f, whites = 4f, blacks = -6f, temperature = 10f, tint = -4f,
            vibrance = 14f, saturation = -3f, vignette = 22f, grain = 35f, grainSize = 42f
        ),
        toneCurve = ToneCurve(
            master = listOf(CurvePoint(0f, 0.02f), CurvePoint(0.5f, 0.55f), CurvePoint(1f, 0.98f)),
            red = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.6f), CurvePoint(1f, 1f)),
            green = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.48f), CurvePoint(1f, 1f)),
            blue = listOf(CurvePoint(0f, 0.03f), CurvePoint(1f, 0.95f))
        ),
        hsl = HslAdjustments()
            .withBand(HslColor.RED, HslBand(hue = 10f, saturation = -15f, luminance = 5f))
            .withBand(HslColor.BLUE, HslBand(hue = -20f, saturation = -30f, luminance = 8f)),
        colorGrading = ColorGrading(
            shadows = SplitTone(hue = 200f, saturation = 18f),
            midtones = SplitTone(hue = 40f, saturation = 5f),
            highlights = SplitTone(hue = 35f, saturation = 14f),
            balance = 12f
        ),
        geometry = Geometry(rotation = 90, flipHorizontal = true, flipVertical = false),
        watermark = WatermarkConfig(
            mode = WatermarkMode.EXIF,
            template = "{model} | {lens} | {aperture} {shutter} {iso}",
            fontSizePercent = 3.5f,
            color = 0xFFFFFF,
            alpha = 0.8f,
            position = WatermarkPosition.BOTTOM_LEFT,
            marginPercent = 4f
        )
    )

    @Test
    fun roundTripPreservesAllFields() {
        val params = richParams()
        val json = PresetStore.encode(params)
        val decoded = PresetStore.decode(json)
        assertEquals(params, decoded)
    }

    @Test
    fun decodesLegacyV1Json() {
        // v1 只有 6 个调色字段，没有曲线 / 混色 / 分级 / 几何
        val legacy = """
            {
              "lutPath": "/data/luts/old.cube",
              "lutStrength": 0.75,
              "adjustments": {
                "brightness": 12.0,
                "contrast": 3.0,
                "saturation": -5.0,
                "temperature": 8.0,
                "tint": -2.0,
                "vignette": 10.0
              },
              "watermark": {
                "mode": "NONE",
                "text": "",
                "template": "{model}",
                "fontSizePercent": 3.0,
                "color": -1,
                "alpha": 0.9,
                "position": "BOTTOM_RIGHT",
                "marginPercent": 3.0
              }
            }
        """.trimIndent()
        val decoded = PresetStore.decode(legacy)
        assertEquals("/data/luts/old.cube", decoded.lutPath)
        assertEquals(0.75f, decoded.lutStrength, 0f)
        assertEquals(12f, decoded.adjustments.brightness, 0f)
        assertEquals(-5f, decoded.adjustments.saturation, 0f)
        // 新增字段使用默认值
        assertEquals(0f, decoded.adjustments.exposure, 0f)
        assertEquals(0f, decoded.adjustments.highlights, 0f)
        assertEquals(35f, decoded.adjustments.grainSize, 0f)
        assertTrue(decoded.toneCurve.isIdentity)
        assertTrue(decoded.hsl.isNeutral)
        assertTrue(decoded.colorGrading.isNeutral)
        assertTrue(decoded.geometry.isIdentity)
    }

    @Test
    fun ignoresUnknownFutureFields() {
        val json = """{"lutStrength":0.5,"someFutureField":{"a":1},"adjustments":{"exposure":20.0}}"""
        val decoded = PresetStore.decode(json)
        assertEquals(0.5f, decoded.lutStrength, 0f)
        assertEquals(20f, decoded.adjustments.exposure, 0f)
        assertNull(decoded.lutPath)
    }

    @Test
    fun minimalJsonDecodesWithDefaults() {
        val decoded = PresetStore.decode("{}")
        assertEquals(EditParams(), decoded)
    }
}
