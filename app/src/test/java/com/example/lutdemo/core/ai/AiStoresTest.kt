package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.CropRect
import com.example.lutdemo.core.params.CurvePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiStoresTest {

    @Test
    fun `AI 配置编解码往返`() {
        val cfg = AiConfig(
            provider = AiProvider.OPENAI_COMPATIBLE,
            apiKey = "sk-test",
            model = "llava:7b",
            baseUrl = "http://10.0.2.2:11434/v1",
            temperature = 0.6f
        )
        val decoded = AiConfigStore.decode(AiConfigStore.encode(cfg))
        assertEquals(cfg, decoded)
        assertEquals(0.6f, decoded.temperature, 1e-4f)
    }

    @Test
    fun `配置解码容忍未来新增字段`() {
        val decoded = AiConfigStore.decode("""{"provider":"GEMINI","apiKey":"k","future":123}""")
        assertEquals(AiProvider.GEMINI, decoded.provider)
        assertEquals("k", decoded.apiKey)
    }

    @Test
    fun `历史编解码往返并保留方案细节`() {
        val variant = AiVariant(
            name = "胶片氛围", scene = "夜景", summary = "压高光",
            lutId = "cinestill_800t", lutStrength = 0.7f,
            adjustments = Adjustments(exposure = -5f, grain = 8f),
            curve = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
            crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f),
            confidence = 0.88f
        )
        val entries = listOf(
            AiHistoryEntry(id = 1L, time = 1000L, task = AiTask.STYLES, instruction = "复古胶片",
                model = "gemini-2.5-flash", offline = false, variant = variant)
        )
        val decoded = AiHistoryStore.decode(AiHistoryStore.encode(entries))
        assertEquals(1, decoded.size)
        assertEquals(entries[0], decoded[0])
        assertEquals("胶片氛围", decoded[0].variant.name)
        assertEquals(-5f, decoded[0].variant.adjustments.exposure, 1e-4f)
    }

    @Test
    fun `历史编码夹到上限且坏数据返回空`() {
        val entries = (1..20).map { AiHistoryEntry(id = it.toLong(), variant = AiVariant(name = "v$it")) }
        val encoded = AiHistoryStore.encode(entries)
        assertEquals(AiHistoryStore.MAX_ENTRIES, AiHistoryStore.decode(encoded).size)
        assertTrue(AiHistoryStore.decode("").isEmpty())
        assertTrue(AiHistoryStore.decode("不是 JSON").isEmpty())
    }

    @Test
    fun `结果转历史条目保留模型与离线标记`() {
        val result = AiResult(
            task = AiTask.STYLES,
            variants = listOf(AiVariant(name = "A"), AiVariant(name = "B")),
            model = "gemini-2.5-flash",
            offline = false
        )
        val entries = AiHistoryStore.fromResult(result, "电影感", 500L, 1234L)
        assertEquals(2, entries.size)
        assertEquals(500L, entries[0].id)
        assertEquals(501L, entries[1].id)
        assertEquals(1234L, entries[0].time)
        assertEquals("电影感", entries[0].instruction)
        assertEquals(AiTask.STYLES, entries[0].task)
        assertEquals("gemini-2.5-flash", entries[0].model)
        assertEquals("A·电影感", entries[0].title)
    }

    @Test
    fun `离线结果条目标记 offline`() {
        val result = AiResult(variants = listOf(AiVariant(name = "本地智能")), model = "local", offline = true)
        val entry = AiHistoryStore.fromResult(result, "", 1L, 2L).first()
        assertTrue(entry.offline)
        assertEquals("本地智能", entry.title)
    }
}
