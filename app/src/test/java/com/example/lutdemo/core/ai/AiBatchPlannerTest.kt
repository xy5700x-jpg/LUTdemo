package com.example.lutdemo.core.ai

import com.example.lutdemo.core.export.ExportSettings
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.LocalAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiBatchPlannerTest {

    private val geminiWithKey = AiConfig(apiKey = "free-key")
    private val compatible = AiConfig(
        provider = AiProvider.OPENAI_COMPATIBLE,
        baseUrl = "http://10.0.2.2:11434/v1",
        model = "llava"
    )
    private val options = AiBatchOptions()

    private fun result(vararg variants: AiVariant) = AiResult(
        task = AiTask.STYLES,
        variants = variants.toList(),
        model = "gemini-2.5-flash"
    )

    private fun variant(name: String, exposure: Float = 10f) = AiVariant(
        name = name,
        adjustments = Adjustments(exposure = exposure)
    )

    // ---------------- 云端 / 离线判定 ----------------

    @Test
    fun `Gemini 有 Key 才走云端`() {
        assertTrue(AiBatchPlanner.needsCloud(geminiWithKey, options))
        assertFalse(AiBatchPlanner.needsCloud(AiConfig(), options))
    }

    @Test
    fun `兼容端点需要 baseUrl`() {
        assertTrue(AiBatchPlanner.needsCloud(compatible, options))
        assertFalse(
            AiBatchPlanner.needsCloud(
                compatible.copy(baseUrl = ""), options
            )
        )
    }

    @Test
    fun `仅离线顾问时一律不联网`() {
        assertFalse(AiBatchPlanner.needsCloud(geminiWithKey, options.copy(offlineOnly = true)))
        assertFalse(AiBatchPlanner.needsCloud(compatible, options.copy(offlineOnly = true)))
    }

    @Test
    fun `离线原因区分强制离线与未配置`() {
        assertTrue(AiBatchPlanner.offlineReason(geminiWithKey, options.copy(offlineOnly = true)).contains("已选择"))
        assertTrue(AiBatchPlanner.offlineReason(AiConfig(), options).contains("Gemini Key"))
        assertTrue(AiBatchPlanner.offlineReason(compatible.copy(baseUrl = ""), options).contains("端点"))
    }

    @Test
    fun `点评任务在批量下回退为自动修图`() {
        assertEquals(AiTask.AUTO, options.copy(task = AiTask.CRITIQUE).effectiveTask)
        assertEquals(AiTask.INSTRUCTION, options.copy(task = AiTask.INSTRUCTION).effectiveTask)
        assertEquals(0f, options.copy(strength = -3f).strengthClamped, 1e-6f)
        assertEquals(1f, options.copy(strength = 9f).strengthClamped, 1e-6f)
    }

    // ---------------- 请求 / 缓存 ----------------

    @Test
    fun `批量请求不带单张当前参数摘要`() {
        val request = AiBatchPlanner.requestFor(
            options.copy(task = AiTask.INSTRUCTION, instruction = "  日系清新  "),
            geminiWithKey,
            "portra_400（Portra）"
        )
        assertEquals(AiTask.INSTRUCTION, request.task)
        assertEquals("  日系清新  ", request.instruction)
        assertEquals("", request.currentSummary)
        assertEquals("portra_400（Portra）", request.lutChoices)
        assertEquals(geminiWithKey, request.config)
    }

    @Test
    fun `缓存键稳定且能区分图片与配置`() {
        val a = AiBatchPlanner.cacheKey("content://1", options, geminiWithKey, 7)
        assertEquals(a, AiBatchPlanner.cacheKey("content://1", options, geminiWithKey, 7))
        assertNotEquals(a, AiBatchPlanner.cacheKey("content://2", options, geminiWithKey, 7))
        // 强度只影响参数落地，不改变分析请求，因此应继续复用缓存
        assertEquals(a, AiBatchPlanner.cacheKey("content://1", options.copy(strength = 0.5f), geminiWithKey, 7))
        assertNotEquals(a, AiBatchPlanner.cacheKey("content://1", options.copy(task = AiTask.INSTRUCTION, instruction = "冷一点"), geminiWithKey, 7))
        assertNotEquals(a, AiBatchPlanner.cacheKey("content://1", options.copy(offlineOnly = true), geminiWithKey, 7))
        assertNotEquals(a, AiBatchPlanner.cacheKey("content://1", options, geminiWithKey.copy(model = "gemini-2.0-flash"), 7))
        assertNotEquals(a, AiBatchPlanner.cacheKey("content://1", options, compatible, 7))
        assertNotEquals(a, AiBatchPlanner.cacheKey("content://1", options, geminiWithKey, 8))
        assertTrue(a.contains("AUTO"))
    }

    // ---------------- 方案选择 / 命名 / 序号 ----------------

    @Test
    fun `默认只落地第一套方案`() {
        val r = result(variant("A"), variant("B"), variant("C"))
        assertEquals(listOf("A"), AiBatchPlanner.variantsOf(r, options).map { it.name })
        assertEquals(1, AiBatchPlanner.variantsOf(r, options.copy(task = AiTask.STYLES, everyVariant = false)).size)
    }

    @Test
    fun `风格候选可每套各导出一份且最多三份`() {
        val r = result(variant("A"), variant("B"), variant("C"), variant("D"))
        val opts = options.copy(task = AiTask.STYLES, everyVariant = true)
        assertEquals(listOf("A", "B", "C"), AiBatchPlanner.variantsOf(r, opts).map { it.name })
        assertTrue(AiBatchPlanner.needsVariantSuffix(opts, 3))
        assertFalse(AiBatchPlanner.needsVariantSuffix(opts, 1))
    }

    @Test
    fun `空结果不产生导出`() {
        assertTrue(AiBatchPlanner.variantsOf(result(), options).isEmpty())
    }

    @Test
    fun `多候选文件名带方案名后缀且单候选保持原模板`() {
        val settings = ExportSettings(fileNamePattern = "AI_{name}_{seq}")
        val opts = options.copy(task = AiTask.STYLES, everyVariant = true)
        val withSuffix = AiBatchPlanner.settingsFor(settings, variant("电影感青橙"), opts, 3)
        assertEquals("AI_{name}_{seq}_电影感青橙", withSuffix.fileNamePattern)
        assertEquals(settings, AiBatchPlanner.settingsFor(settings, variant("A"), opts, 1))
        assertEquals(settings, AiBatchPlanner.settingsFor(settings, variant("A"), options, 3))
    }

    @Test
    fun `导出序号在多候选时按图片与候选展开`() {
        assertEquals(3, AiBatchPlanner.seqOf(2, 0, 1))
        assertEquals(5, AiBatchPlanner.seqOf(1, 1, 3))
        assertEquals(7, AiBatchPlanner.seqOf(2, 0, 3))
    }

    // ---------------- 基线与强度 ----------------

    @Test
    fun `基线可选中性参数或当前编辑参数`() {
        val current = EditParams(adjustments = Adjustments(exposure = 40f))
        assertEquals(0f, AiBatchPlanner.baseParams(options, current).adjustments.exposure, 1e-6f)
        assertEquals(40f, AiBatchPlanner.baseParams(options.copy(neutralBase = false), current).adjustments.exposure, 1e-6f)
    }

    @Test
    fun `强度 0 保持基线 1 等于完整方案`() {
        val base = EditParams(adjustments = Adjustments(exposure = 20f))
        val v = variant("A", exposure = -10f)
        val zero = AiBatchPlanner.paramsFor(v, base, null, 5L, options.copy(strength = 0f))
        assertEquals(20f, zero.params.adjustments.exposure, 1e-4f)
        val full = AiBatchPlanner.paramsFor(v, base, null, 5L, options.copy(strength = 1f))
        assertEquals(-10f, full.params.adjustments.exposure, 1e-4f)
        val half = AiBatchPlanner.paramsFor(v, base, null, 5L, options.copy(strength = 0.5f))
        assertEquals(5f, half.params.adjustments.exposure, 1e-4f)
    }

    @Test
    fun `主体蒙版在多候选之间不撞 id`() {
        val v = AiVariant(
            subject = AiSubjectHint(
                left = 0.2f, top = 0.2f, right = 0.8f, bottom = 0.8f,
                adjustments = LocalAdjustments(exposure = 12f)
            )
        )
        val first = AiBatchPlanner.paramsFor(v, EditParams(), null, 100L, options)
        val second = AiBatchPlanner.paramsFor(v, EditParams(), null, first.nextMaskId, options)
        assertEquals(1, first.params.localMasks.size)
        assertEquals(100L, first.params.localMasks.first().id)
        assertEquals(101L, second.params.localMasks.first().id)
        assertEquals(102L, second.nextMaskId)
    }

    // ---------------- 报告与文案 ----------------

    @Test
    fun `报告汇总成功失败导出数与来源`() {
        val report = AiBatchReport(
            total = 10, done = 8, failed = 2, exported = 12,
            cloud = 6, offline = 4, errors = listOf("第 3 张：解码失败", "第 9 张：编码失败")
        )
        val text = report.message()
        assertTrue(text.contains("8/10 张"))
        assertTrue(text.contains("导出 12 个文件"))
        assertTrue(text.contains("云端 6 / 离线 4"))
        assertTrue(text.contains("失败 2 张"))
        assertTrue(text.contains("解码失败"))
        assertFalse(text.contains("编码失败")) // 只展示首条，避免刷屏
        assertTrue(report.message(cancelled = true).startsWith("AI 批量已取消"))
    }

    @Test
    fun `错误信息压成一行并限长`() {
        val e = IllegalStateException("  第一行\n第二行  ")
        assertEquals("第一行 第二行", AiBatchPlanner.readableError(e))
        assertTrue(AiBatchPlanner.readableError(IllegalStateException("x".repeat(300))).length <= 90)
        assertEquals("未知错误", AiBatchPlanner.readableError(IllegalStateException("   ")))
    }

    @Test
    fun `设置说明体现任务服务与强度`() {
        val text = AiBatchPlanner.describe(
            options.copy(task = AiTask.INSTRUCTION, instruction = "  冷一点 ", strength = 0.5f),
            geminiWithKey
        )
        assertTrue(text.contains("指令修图"))
        assertTrue(text.contains("Gemini"))
        assertTrue(text.contains("强度 50%"))
        assertTrue(
            AiBatchPlanner.describe(options.copy(offlineOnly = true), geminiWithKey).contains("仅离线顾问")
        )
        assertTrue(
            AiBatchPlanner.describe(options.copy(task = AiTask.STYLES, everyVariant = true), compatible)
                .contains("每套候选各导出一份")
        )
    }
}
