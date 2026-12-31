package com.example.lutdemo.core.params

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XmpPresetTest {

    private val sampleAttr = """
        <rdf:Description rdf:about=""
            xmlns:crs="http://ns.adobe.com/camera-raw-settings/1.0/"
            crs:Version="15.0"
            crs:ProcessVersion="11.0"
            crs:Exposure2012="+0.65"
            crs:Contrast2012="+25"
            crs:Highlights2012="-30"
            crs:Shadows2012="+40"
            crs:Whites2012="+10"
            crs:Blacks2012="-20"
            crs:IncrementalTemperature="+8"
            crs:IncrementalTint="-3"
            crs:Vibrance="+15"
            crs:Saturation="-5"
            crs:Clarity2012="+20"
            crs:Texture="+12"
            crs:Dehaze="+10"
            crs:Sharpness="45"
            crs:LuminanceSmoothing="20"
            crs:GrainAmount="30"
            crs:PostCropVignetteAmount="-25"
            crs:SplitToningShadowHue="220"
            crs:SplitToningShadowSaturation="15"
            crs:SplitToningHighlightHue="40"
            crs:SplitToningHighlightSaturation="20"
            crs:SplitToningBalance="10"
            crs:HueAdjustmentRed="-8"
            crs:SaturationAdjustmentBlue="+20"
            crs:LuminanceAdjustmentGreen="+12">
          <crs:ToneCurvePV2012>
            <rdf:Seq>
              <rdf:li>0, 0</rdf:li>
              <rdf:li>64, 70</rdf:li>
              <rdf:li>128, 140</rdf:li>
              <rdf:li>255, 255</rdf:li>
            </rdf:Seq>
          </crs:ToneCurvePV2012>
        </rdf:Description>
    """.trimIndent()

    @Test
    fun parsesCoreAdjustments() {
        val p = XmpPreset.parse(sampleAttr)
        assertNotNull(p)
        p!!
        // 曝光 0.65EV → 32.5（本应用 ±100 = ±2EV）
        assertEquals(32.5f, p.adjustments.exposure, 0.01f)
        assertEquals(25f, p.adjustments.contrast, 0.01f)
        assertEquals(-30f, p.adjustments.highlights, 0.01f)
        assertEquals(40f, p.adjustments.shadows, 0.01f)
        assertEquals(10f, p.adjustments.whites, 0.01f)
        assertEquals(-20f, p.adjustments.blacks, 0.01f)
        assertEquals(8f, p.adjustments.temperature, 0.01f)
        assertEquals(-3f, p.adjustments.tint, 0.01f)
        assertEquals(15f, p.adjustments.vibrance, 0.01f)
        assertEquals(-5f, p.adjustments.saturation, 0.01f)
    }

    @Test
    fun parsesDetailAndFilm() {
        val p = XmpPreset.parse(sampleAttr)!!
        assertEquals(20f, p.detail.clarity, 0.01f)
        assertEquals(12f, p.detail.texture, 0.01f)
        assertEquals(10f, p.detail.dehaze, 0.01f)
        assertEquals(30f, p.detail.sharpen, 0.01f) // 45 / 1.5
        assertEquals(20f, p.detail.denoise, 0.01f)
        assertEquals(30f, p.adjustments.grain, 0.01f)
        // LR 晕影 -25 表示变暗 → 本应用 +25
        assertEquals(25f, p.adjustments.vignette, 0.01f)
    }

    @Test
    fun parsesColorGrading() {
        val p = XmpPreset.parse(sampleAttr)!!
        assertEquals(220f, p.colorGrading.shadows.hue, 0.01f)
        assertEquals(15f, p.colorGrading.shadows.saturation, 0.01f)
        assertEquals(40f, p.colorGrading.highlights.hue, 0.01f)
        assertEquals(20f, p.colorGrading.highlights.saturation, 0.01f)
        assertEquals(10f, p.colorGrading.balance, 0.01f)
    }

    @Test
    fun parsesHslBands() {
        val p = XmpPreset.parse(sampleAttr)!!
        assertEquals(-8f, p.hsl.red.hue, 0.01f)
        assertEquals(20f, p.hsl.blue.saturation, 0.01f)
        assertEquals(12f, p.hsl.green.luminance, 0.01f)
        // 未指定的色系保持中性
        assertEquals(0f, p.hsl.orange.hue, 0.01f)
    }

    @Test
    fun parsesToneCurvePoints() {
        val p = XmpPreset.parse(sampleAttr)!!
        assertTrue("曲线应被修改", !p.toneCurve.isIdentity)
        val table = com.example.lutdemo.core.adjust.CurveMath.table(p.toneCurve.master)
        // 128 → 140（归一化 140/255）
        assertEquals(140f / 255f, table[128], 0.02f)
        // 分通道曲线保持恒等
        assertEquals(128 / 255f, com.example.lutdemo.core.adjust.CurveMath.table(p.toneCurve.red)[128], 0.001f)
    }

    @Test
    fun rejectsNonPresetText() {
        assertNull(XmpPreset.parse("hello world"))
        assertNull(XmpPreset.parse(""))
        // 只有版本号、没有任何调色项的 XMP 视为无效
        assertNull(XmpPreset.parse("<rdf:Description crs:Version=\"15.0\" crs:ProcessVersion=\"11.0\"/>"))
    }

    @Test
    fun absoluteTemperatureIsIgnored() {
        // 绝对色温（如 5600）无法映射成相对滑块，应忽略
        val text = "<rdf:Description crs:Temperature=\"5600\" crs:Exposure2012=\"+0.5\"/>"
        val p = XmpPreset.parse(text)!!
        assertEquals(0f, p.adjustments.temperature, 0.01f)
        assertEquals(25f, p.adjustments.exposure, 0.01f)
    }

    @Test
    fun elementStyleAttributesAlsoWork() {
        val text = """
            <rdf:Description>
              <crs:Exposure2012>1.0</crs:Exposure2012>
              <crs:Contrast2012>-40</crs:Contrast2012>
            </rdf:Description>
        """.trimIndent()
        val p = XmpPreset.parse(text)!!
        assertEquals(50f, p.adjustments.exposure, 0.01f)
        assertEquals(-40f, p.adjustments.contrast, 0.01f)
    }
}
