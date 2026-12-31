package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.EditParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEngineTest {

    private class FakeBackend(
        private val replies: Map<String, String>,
        private val failures: Map<String, Int> = emptyMap()
    ) : AiTextBackend {
        val calls = ArrayList<String>()
        var lastPrompt: String = ""
        override fun generate(prompt: String, imageBase64: String?, config: AiConfig, model: String): String {
            calls += model
            lastPrompt = prompt
            failures[model]?.let { throw AiHttpException(it, "模拟错误") }
            return replies[model] ?: "{}"
        }
    }

    private fun request(config: AiConfig = AiConfig(apiKey = "k"), task: AiTask = AiTask.AUTO) =
        AiRequest(task = task, config = config, lutChoices = "a（甲）", currentSummary = "曝光=10")

    private val okJson = """{"variants":[{"name":"方案","exposure":9}]}"""

    @Test
    fun `模型 404 时自动回退到下一个可用模型`() {
        val backend = FakeBackend(
            replies = mapOf("gemini-2.0-flash" to okJson, "gemini-1.5-flash" to okJson),
            failures = mapOf("gemini-2.5-flash" to 404)
        )
        val result = AiEngine.analyze(request(), "base64", backend)
        assertEquals("gemini-2.0-flash", result.model)
        assertEquals(9f, result.variants[0].adjustments.exposure, 1e-4f)
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.0-flash"), backend.calls)
        assertTrue(backend.lastPrompt.contains("曝光=10"))
        assertTrue(backend.lastPrompt.contains("a（甲）"))
    }

    @Test
    fun `解析失败也换模型重试`() {
        val backend = FakeBackend(
            replies = mapOf("gemini-2.5-flash" to "模型不想回答", "gemini-2.0-flash" to okJson)
        )
        val result = AiEngine.analyze(request(), null, backend)
        assertEquals("gemini-2.0-flash", result.model)
        assertEquals(2, backend.calls.size)
    }

    @Test
    fun `配额错误不换模型 直接给可读原因`() {
        val backend = FakeBackend(replies = emptyMap(), failures = mapOf("gemini-2.5-flash" to 429))
        val error = runCatching { AiEngine.analyze(request(), null, backend) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message!!.contains("额度"))
        assertEquals(1, backend.calls.size)
    }

    @Test
    fun `自定义模型排在最前且不重复`() {
        val backend = FakeBackend(replies = mapOf("custom-flash" to okJson))
        val cfg = AiConfig(apiKey = "k", model = "custom-flash")
        val result = AiEngine.analyze(request(cfg), null, backend)
        assertEquals("custom-flash", result.model)
        assertEquals(listOf("custom-flash"), backend.calls)
        assertEquals(listOf("custom-flash", "gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash"),
            AiBackends.models(cfg))
    }

    @Test
    fun `兼容端点只用自己的模型`() {
        val cfg = AiConfig(provider = AiProvider.OPENAI_COMPATIBLE, model = "llava", baseUrl = "http://x/v1")
        assertEquals(listOf("llava"), AiBackends.models(cfg))
        assertTrue(AiBackends.backend(cfg) is OpenAiCompatibleBackend)
    }

    @Test
    fun `全部模型失败时给出可读汇总`() {
        val backend = FakeBackend(
            replies = emptyMap(),
            failures = mapOf("gemini-2.5-flash" to 404, "gemini-2.0-flash" to 400, "gemini-1.5-flash" to 404)
        )
        val error = runCatching { AiEngine.analyze(request(), null, backend) }.exceptionOrNull()
        assertTrue(error!!.message!!.contains("没有可用的 AI 模型"))
        assertEquals(3, backend.calls.size)
    }

    @Test
    fun `云端失败降级到离线顾问并带上原因`() {
        val r = AiEngine.fallback(AiImageStats(meanLuma = 0.2f, darkRatio = 0.8f), "网络超时")
        assertTrue(r.offline)
        assertEquals("local", r.model)
        assertEquals(1, r.variants.size)
        assertTrue(r.critique.contains("网络超时"))
        assertEquals("夜景暗光", r.variants[0].scene)
    }

    @Test
    fun `当前参数摘要列出非零项与结构信息`() {
        val p = EditParams(
            adjustments = Adjustments(exposure = 12f, contrast = -8f),
            lutPath = "/data/luts/fuji_400h.cube",
            lutStrength = 0.8f
        )
        val text = AiEngine.currentSummary(p)
        assertTrue(text.contains("曝光=12"))
        assertTrue(text.contains("对比=-8"))
        assertTrue(text.contains("fuji_400h.cube"))
        assertTrue(text.contains("80%"))
        assertTrue(text.contains("局部蒙版 0 个"))
        assertTrue(text.contains("几何：未调整"))
    }

    @Test
    fun `中性参数摘要标注全部中性`() {
        assertTrue(AiEngine.currentSummary(EditParams()).contains("（全部中性）"))
    }

    @Test
    fun `LUT 清单格式化`() {
        assertEquals("a（甲） | b（乙）", AiEngine.lutChoices(listOf("a" to "甲", "b" to "乙")))
    }
}
