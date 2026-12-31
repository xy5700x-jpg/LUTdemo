package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.CropRect
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiVariantFormatTest {

    @Test
    fun `空方案显示保持原状`() {
        assertEquals("保持原状", AiVariantFormat.brief(AiVariant()))
    }

    @Test
    fun `摘要列出关键参数与结构项`() {
        val v = AiVariant(
            lutId = "portra_warm",
            adjustments = Adjustments(exposure = 12f, highlights = -20f, temperature = 6f),
            curve = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.6f), CurvePoint(1f, 1f)),
            hsl = HslAdjustments().copy(blue = HslBand(saturation = 20f)),
            detail = DetailAdjustments(clarity = 8f),
            crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f),
            subject = AiSubjectHint()
        )
        val text = AiVariantFormat.brief(v)
        listOf("曝光12", "高光-20", "色温6", "LUT:portra_warm", "曲线3点", "混色:蓝", "细节", "构图建议", "主体蒙版")
            .forEach { assertTrue("缺少 $it", text.contains(it)) }
    }

    @Test
    fun `结果标签区分离线与云端并显示置信度`() {
        val cloud = AiResult(model = "gemini-2.5-flash")
        val local = AiResult(model = "local", offline = true)
        val v = AiVariant(confidence = 0.75f)
        assertEquals("gemini-2.5-flash · 置信度 75%", AiVariantFormat.tag(cloud, v))
        assertEquals("离线顾问 · 置信度 75%", AiVariantFormat.tag(local, v))
    }
}
