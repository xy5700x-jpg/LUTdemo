package com.example.lutdemo.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderPresetsTest {

    @Test
    fun `预设清单完整且字段合法`() {
        assertTrue(AiProviderPresets.ALL.size >= 7)
        assertEquals(AiProviderPresets.ALL.size, AiProviderPresets.ALL.map { it.id }.toSet().size)
        assertEquals(AiProviderPresets.ALL.size, AiProviderPresets.ALL.map { it.label }.toSet().size)
        AiProviderPresets.ALL.forEach { p ->
            assertTrue("${p.id} 端点非法", p.baseUrl.startsWith("http://") || p.baseUrl.startsWith("https://"))
            assertFalse("${p.id} 端点带尾斜杠", p.baseUrl.endsWith("/"))
            assertTrue("${p.id} 模型名为空", p.model.isNotBlank())
            assertTrue("${p.id} 缺少 Key 提示", p.keyHint.isNotBlank())
            assertTrue("${p.id} 缺少说明", p.note.isNotBlank())
        }
    }

    @Test
    fun `首推智谱免费视觉模型`() {
        val zhipu = AiProviderPresets.ZHIPU
        assertTrue(zhipu.free)
        assertTrue(zhipu.vision)
        assertEquals("glm-4v-flash", zhipu.model)
        assertEquals("https://open.bigmodel.cn/api/paas/v4", zhipu.baseUrl)
        assertEquals(zhipu, AiProviderPresets.ALL.first())
    }

    @Test
    fun `套用预设填端点模型并按视觉能力决定传图`() {
        val origin = AiConfig(apiKey = "my-key", temperature = 0.5f)
        AiProviderPresets.ALL.forEach { p ->
            val cfg = AiProviderPresets.apply(origin, p)
            assertEquals(AiProvider.OPENAI_COMPATIBLE, cfg.provider)
            assertEquals(p.baseUrl, cfg.baseUrl)
            assertEquals(p.model, cfg.model)
            assertEquals(p.vision, cfg.sendImage)
            assertEquals("my-key", cfg.apiKey)
            assertEquals(0.5f, cfg.temperature, 1e-4f)
        }
    }

    @Test
    fun `DeepSeek 预设自动切纯文本模式`() {
        val cfg = AiProviderPresets.apply(AiConfig(), AiProviderPresets.DEEPSEEK)
        assertFalse(cfg.sendImage)
        assertFalse(AiProviderPresets.DEEPSEEK.vision)
    }

    @Test
    fun `按端点匹配预设且允许改模型名`() {
        AiProviderPresets.ALL.forEach { p ->
            val cfg = AiProviderPresets.apply(AiConfig(), p)
            assertEquals(p.id, AiProviderPresets.match(cfg)?.id)
            // 用户自行换同家其它模型，仍应命中同一预设（提示不消失）
            val renamed = cfg.copy(model = "another-model")
            assertEquals(p.id, AiProviderPresets.match(renamed)?.id)
            // 容忍尾斜杠与空白
            assertEquals(p.id, AiProviderPresets.match(cfg.copy(baseUrl = " ${p.baseUrl}/ "))?.id)
        }
    }

    @Test
    fun `Gemini 与自定义端点不命中预设`() {
        assertNull(AiProviderPresets.match(AiConfig()))
        assertNull(
            AiProviderPresets.match(
                AiConfig(provider = AiProvider.OPENAI_COMPATIBLE, baseUrl = "http://my-gateway/v1", model = "x")
            )
        )
        assertNull(AiProviderPresets.match(AiConfig(provider = AiProvider.OPENAI_COMPATIBLE, baseUrl = "")))
    }

    @Test
    fun `统计摘要包含关键指标且纯文本提示词附带说明`() {
        val stats = AiImageStats(
            meanLuma = 0.18f, p05 = 0.02f, p95 = 0.6f, stdLuma = 0.12f,
            meanSaturation = 0.25f, warmth = -0.1f, darkRatio = 0.4f, brightRatio = 0.01f,
            blueRatio = 0.2f, greenRatio = 0.05f, skinRatio = 0.1f
        )
        val summary = stats.summary()
        assertTrue(summary.contains("18%"))
        assertTrue(summary.contains("偏冷"))
        assertTrue(summary.contains("肤色占比"))
        val prompt = AiPrompt.build(AiRequest(task = AiTask.AUTO, statsSummary = summary))
        assertTrue(prompt.contains("未附带图片"))
        assertTrue(prompt.contains("平均亮度 18%"))
        // 未提供摘要时不出现无图说明
        assertFalse(AiPrompt.build(AiRequest(task = AiTask.AUTO)).contains("未附带图片"))
    }

    @Test
    fun `旧配置缺少 sendImage 字段时默认传图`() {
        val legacy = """{"provider":"OPENAI_COMPATIBLE","apiKey":"k","model":"m","baseUrl":"http://x/v1","temperature":0.3}"""
        val cfg = AiConfigStore.decode(legacy)
        assertTrue(cfg.sendImage)
        // 新字段序列化往返保持
        val textOnly = cfg.copy(sendImage = false)
        assertFalse(AiConfigStore.decode(AiConfigStore.encode(textOnly)).sendImage)
    }

    @Test
    fun `批量请求构造透传统计摘要且缓存键区分传图模式`() {
        val options = AiBatchOptions()
        val cfg = AiProviderPresets.apply(AiConfig(apiKey = "k"), AiProviderPresets.DEEPSEEK)
        val request = AiBatchPlanner.requestFor(options, cfg, "luts", statsSummary = "平均亮度 18%")
        assertEquals("平均亮度 18%", request.statsSummary)
        assertEquals("", request.currentSummary)
        val withImage = cfg.copy(sendImage = true)
        assertTrue(
            AiBatchPlanner.cacheKey("uri", options, cfg, 1) !=
                AiBatchPlanner.cacheKey("uri", options, withImage, 1)
        )
        assertTrue(AiBatchPlanner.describe(options, cfg).contains("纯文本"))
    }
}