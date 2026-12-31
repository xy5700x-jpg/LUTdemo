package com.example.lutdemo.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiResponseParserTest {

    private val full = """
{
  "scene": "海边黄昏人像",
  "critique": "高光可以再压一点",
  "variants": [
    {
      "name": "胶片氛围", "summary": "提暗部、压高光", "lut": "portra_warm", "lutStrength": 75,
      "exposure": 12, "contrast": -8, "shadows": 20, "highlights": -15,
      "vibrance": 10, "temperature": 6, "grain": 8,
      "curve": [[0,0],[0.25,0.3],[0.75,0.7],[1,1]],
      "hsl": {"blue": {"s": 22, "l": -6}, "orange": {"h": -5}},
      "grading": {"shadows":[220,12],"highlights":[35,6],"balance": 5},
      "detail": {"sharpen": 14, "clarity": 8, "dehaze": 6, "denoise": 5, "texture": -4},
      "film": {"glow": 10, "lightLeak": 4},
      "straighten": 1.5, "crop": [0.05,0.05,0.95,0.92],
      "subject": {"box":[0.2,0.15,0.8,0.9],"invert":false,"label":"人物","exposure":9,"saturation":5},
      "confidence": 88
    },
    {"name":"自然还原","summary":"尽量不改","lut":"none","exposure":3}
  ]
}
""".trimIndent()

    @Test
    fun `完整方案解析到所有参数层`() {
        val result = AiResponseParser.parse(full, AiTask.STYLES, "gemini-2.5-flash")
        assertEquals(2, result.variants.size)
        assertEquals("gemini-2.5-flash", result.model)
        assertEquals("高光可以再压一点", result.critique)
        val v = result.variants[0]
        assertEquals("胶片氛围", v.name)
        assertEquals("海边黄昏人像", v.scene)
        assertEquals("portra_warm", v.lutId)
        assertEquals(0.75f, v.lutStrength, 1e-4f)
        assertEquals(12f, v.adjustments.exposure, 1e-4f)
        assertEquals(-15f, v.adjustments.highlights, 1e-4f)
        assertEquals(4, v.curve.size)
        assertEquals(0.25f, v.curve[1].x, 1e-4f)
        assertEquals(22f, v.hsl.blue.saturation, 1e-4f)
        assertEquals(-5f, v.hsl.orange.hue, 1e-4f)
        assertEquals(220f, v.colorGrading.shadows.hue, 1e-4f)
        assertEquals(14f, v.detail.sharpen, 1e-4f)
        assertEquals(10f, v.film.glow, 1e-4f)
        assertEquals(1.5f, v.straighten, 1e-4f)
        assertNotNull(v.crop)
        assertEquals(0.05f, v.crop!!.left, 1e-4f)
        assertNotNull(v.subject)
        assertEquals("人物", v.subject!!.label)
        assertEquals(9f, v.subject!!.adjustments.exposure, 1e-4f)
        assertEquals(0.88f, v.confidence, 1e-4f)
        assertNull(result.variants[1].lutId)
        assertNull(result.variants[1].crop)
    }

    @Test
    fun `容忍代码块 前后解释文字 字符串数字与缺字段`() {
        val raw = "好的，建议如下：\n```json\n" +
            "{\"scene\":\"夜景\",\"variants\":[{\"name\":\"夜色\",\"exposure\":\"18\",\n" +
            "\"contrast\":\"12%\",\"lut\":\"cinestill_800t\",\"vignette\":-30}]}\n```\n以上。"
        val result = AiResponseParser.parse(raw, AiTask.AUTO, "m")
        assertEquals(1, result.variants.size)
        val v = result.variants[0]
        assertEquals(18f, v.adjustments.exposure, 1e-4f)
        assertEquals(12f, v.adjustments.contrast, 1e-4f)
        assertEquals(0f, v.adjustments.vignette, 1e-4f) // 负值被夹到 0
        assertEquals(0.9f, v.lutStrength, 1e-4f)       // 缺省 90%
        assertEquals("夜景", v.scene)
        assertTrue(v.curve.isEmpty())
    }

    @Test
    fun `兼容旧版顶层单方案输出`() {
        val raw = """{"scene":"室内","summary":"暖一点","lut":"kodak_gold","exposure":10,"temperature":15}"""
        val result = AiResponseParser.parse(raw, AiTask.AUTO, "old")
        assertEquals(1, result.variants.size)
        assertEquals(10f, result.variants[0].adjustments.exposure, 1e-4f)
        assertEquals(15f, result.variants[0].adjustments.temperature, 1e-4f)
        assertEquals("kodak_gold", result.variants[0].lutId)
    }

    @Test
    fun `极端数值全部夹到合法区间`() {
        val raw = """{"variants":[{"name":"暴走","exposure":99999,"grain":-50,"grainSize":999,
            "detail":{"sharpen":500,"denoise":-20},"film":{"glow":900},"straighten":88,
            "grading":{"shadows":[999,999]},"confidence":500,"lutStrength":500}]}"""
        val v = AiResponseParser.parse(raw, AiTask.AUTO, "m").variants[0]
        assertEquals(100f, v.adjustments.exposure, 1e-4f)
        assertEquals(0f, v.adjustments.grain, 1e-4f)
        assertEquals(100f, v.adjustments.grainSize, 1e-4f)
        assertEquals(100f, v.detail.sharpen, 1e-4f)
        assertEquals(0f, v.detail.denoise, 1e-4f)
        assertEquals(100f, v.film.glow, 1e-4f)
        assertEquals(45f, v.straighten, 1e-4f)
        assertEquals(360f, v.colorGrading.shadows.hue, 1e-4f)
        assertEquals(100f, v.colorGrading.shadows.saturation, 1e-4f)
        assertEquals(1f, v.confidence, 1e-4f)
        assertEquals(1f, v.lutStrength, 1e-4f)
    }

    @Test
    fun `点评任务不产生方案且无内容时返回空`() {
        val raw = """{"critique":"1. 高光再压 10\n2. 色温偏冷"}"""
        val result = AiResponseParser.parse(raw, AiTask.CRITIQUE, "m")
        assertTrue(result.variants.isEmpty())
        assertTrue(result.critique.contains("高光再压 10"))
        val empty = AiResponseParser.parse("{}", AiTask.CRITIQUE, "m")
        assertTrue(empty.variants.isEmpty())
    }

    @Test
    fun `JSON 提取能跳过字符串内的大括号`() {
        val raw = "前缀 {\"scene\":\"a}b{c\",\"variants\":[]} 后缀 {\"other\":1}"
        val json = AiResponseParser.extractJsonObject(raw)
        assertEquals("{\"scene\":\"a}b{c\",\"variants\":[]}", json)
        assertTrue(AiResponseParser.parse(raw, AiTask.CRITIQUE, "m").variants.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `没有 JSON 对象时报错`() {
        AiResponseParser.extractJsonObject("模型拒绝回答")
    }

    @Test
    fun `单方案写成对象或缺省 variants 也能读`() {
        val v = AiResponseParser.parse(
            """{"variants":{"name":"单方案","exposure":7}}""", AiTask.AUTO, "m"
        ).variants
        assertEquals(1, v.size)
        assertEquals(7f, v[0].adjustments.exposure, 1e-4f)
    }

    @Test
    fun `主体缺参数或框非法时不生成蒙版`() {
        val raw = """{"variants":[{"subject":{"box":[0.9,0.9,0.1,0.1],"exposure":10}},
            {"subject":{"box":[0.2,0.2,0.8,0.8]}}]}"""
        val variants = AiResponseParser.parse(raw, AiTask.AUTO, "m").variants
        assertNull(variants[0].subject)
        assertNull(variants[1].subject)
    }

    @Test
    fun `曲线点数不足时保持恒等`() {
        val v = AiResponseParser.parse("""{"variants":[{"curve":[[0.3,0.4]]}]}""", AiTask.AUTO, "m")
            .variants[0]
        assertTrue(v.curve.isEmpty())
    }
}
