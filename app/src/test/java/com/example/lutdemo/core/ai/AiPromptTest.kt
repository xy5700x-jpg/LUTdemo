package com.example.lutdemo.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPromptTest {

    private val luts = "portra_warm（人像暖肤） | cinematic_blue（电影蓝）"

    private fun build(task: AiTask, instruction: String = "", summary: String = "") =
        AiPrompt.build(
            AiRequest(
                task = task,
                instruction = instruction,
                lutChoices = luts,
                currentSummary = summary
            )
        )

    @Test
    fun `提示词包含参数字典与可选 LUT 清单`() {
        val prompt = build(AiTask.AUTO)
        listOf("exposure", "curve", "hsl", "grading", "detail", "film", "straighten", "crop", "subject", "lutStrength")
            .forEach { assertTrue("缺少 $it", prompt.contains(it)) }
        assertTrue(prompt.contains("portra_warm"))
        assertTrue(prompt.contains("只输出 JSON"))
    }

    @Test
    fun `任务分支写入不同规则`() {
        assertTrue(build(AiTask.AUTO).contains("只给 1 个方案"))
        assertTrue(build(AiTask.STYLES).contains("给 3 个差异明显的方案"))
        assertTrue(build(AiTask.CRITIQUE).contains("variants 必须是空数组"))
        assertTrue(build(AiTask.INSTRUCTION).contains("先理解用户想要的效果"))
    }

    @Test
    fun `用户指令与当前参数摘要会追加到提示词`() {
        val prompt = build(AiTask.INSTRUCTION, "把天空更蓝", "已生效全局参数：曝光=12")
        assertTrue(prompt.contains("把天空更蓝"))
        assertTrue(prompt.contains("曝光=12"))
        assertTrue(prompt.contains("优先级最高"))
    }

    @Test
    fun `超长指令被截断且清单为空时给出兜底文案`() {
        val prompt = AiPrompt.build(
            AiRequest(task = AiTask.INSTRUCTION, instruction = "蓝".repeat(500), lutChoices = "")
        )
        assertTrue(prompt.contains("无可用内置 LUT"))
        assertTrue(prompt.length < "蓝".repeat(500).length + 3000)
    }

    @Test
    fun `快捷指令清单非空且不重复`() {
        assertTrue(AiPrompt.QUICK_INSTRUCTIONS.size >= 8)
        assertEquals(AiPrompt.QUICK_INSTRUCTIONS.size, AiPrompt.QUICK_INSTRUCTIONS.toSet().size)
    }
}
