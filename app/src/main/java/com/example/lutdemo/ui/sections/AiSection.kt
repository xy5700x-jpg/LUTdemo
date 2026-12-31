package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.ai.AiPrompt
import com.example.lutdemo.core.ai.AiResult
import com.example.lutdemo.core.ai.AiTask
import com.example.lutdemo.core.ai.AiVariantFormat
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「AI」分页：自动修图 / 自然语言指令 / 三套风格候选 / 参数点评 + 方案强度 + 历史重放。
 *
 * 所有 AI 输出都是参数，成片依旧走本机浮点管线，画质与 RAW 无损链路不受影响。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AiSection(state: EditorUiState, viewModel: EditorViewModel) {
    SectionCard(title = "AI 修图") {
        ChipSelector(
            options = AiTask.entries.map { it to it.label },
            selected = state.aiTask,
            onSelect = viewModel::setAiTask
        )

        if (state.aiTask == AiTask.INSTRUCTION) {
            OutlinedTextField(
                value = state.aiInstruction,
                onValueChange = viewModel::setAiInstruction,
                label = { Text("想要什么效果？例如「日系清新一点，把天空更蓝」") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AiPrompt.QUICK_INSTRUCTIONS.forEach { text ->
                    FilterChip(
                        selected = state.aiInstruction == text,
                        onClick = { viewModel.runQuickInstruction(text) },
                        label = { Text(text) }
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { viewModel.runAi() }, enabled = !state.aiLoading) {
                Text(if (state.aiLoading) "分析中…" else "运行 AI")
            }
            OutlinedButton(onClick = viewModel::onAiRetouch, enabled = !state.aiLoading) {
                Text("一键自动")
            }
            OutlinedButton(onClick = viewModel::showAiSettings) { Text("服务设置") }
        }

        val config = state.aiConfig
        Text(
            text = when {
                config.provider == com.example.lutdemo.core.ai.AiProvider.GEMINI && !config.hasKey ->
                    "未配置 Key：可直接用离线顾问，或在「服务设置」一键接入智谱 / 通义 / Kimi 等国内服务"
                config.provider == com.example.lutdemo.core.ai.AiProvider.GEMINI ->
                    "Gemini · ${config.model} · Key 已保存在本机"
                else -> {
                    val preset = com.example.lutdemo.core.ai.AiProviderPresets.match(config)
                    (preset?.label ?: "OpenAI 兼容端点") + " · ${config.model}" +
                        if (!config.sendImage) " · 纯文本模式" else ""
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (state.aiVariants.isNotEmpty()) {
        SectionCard(title = "AI 方案（${state.aiVariants.size}）") {
            val result = AiResult(
                task = state.aiTask,
                variants = state.aiVariants,
                critique = state.aiCritique,
                model = state.aiModel,
                offline = state.aiOffline
            )
            state.aiVariants.forEach { variant ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = variant.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.applyAiVariant(variant) }) {
                                Text("应用")
                            }
                        }
                        if (variant.scene.isNotBlank()) {
                            Text("画面：${variant.scene}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (variant.summary.isNotBlank()) {
                            Text(variant.summary, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            text = AiVariantFormat.brief(variant),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = AiVariantFormat.tag(result, variant),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (state.aiApplied) {
        SectionCard(title = "方案强度") {
            AdjustSlider(
                label = "AI 效果强度",
                value = state.aiStrength,
                valueRange = 0f..1f,
                onChange = viewModel::setAiStrength,
                valueText = "${(state.aiStrength * 100).toInt()}%"
            )
            Text(
                text = "从套用前的参数线性混合到 AI 方案；0% 等于撤销 AI 效果，可随时再用顶部「撤销」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (state.aiCritique.isNotBlank()) {
        SectionCard(title = "点评 / 说明") {
            Text(state.aiCritique, style = MaterialTheme.typography.bodySmall)
        }
    }

    if (state.aiHistory.isNotEmpty()) {
        SectionCard(title = "历史建议（${state.aiHistory.size}）") {
            state.aiHistory.take(8).forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = AiVariantFormat.brief(entry.variant),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { viewModel.applyAiHistory(entry) }) { Text("重放") }
                }
            }
            TextButton(onClick = viewModel::clearAiHistory) { Text("清空历史") }
        }
    }

    SectionCard(title = "工作方式") {
        Text(
            text = "AI 只回参数 JSON，不生成像素、不替换图片：成片仍由本机全分辨率浮点管线完成，" +
                "因此 JPEG / RAW / 16bit 导出的近无损链路完全不变。" +
                "云端模式只上传长边 1024px 的压缩预览（原图与 RAW 数据不上传）；" +
                "支持智谱 / 通义 / Kimi / 硅基流动 / 豆包 / DeepSeek 一键接入与本地 Ollama，" +
                "纯文本模型自动改为只发统计摘要、不传图。" +
                "未配 Key 或云端失败时自动降级为完全离线的本地统计顾问。" +
                "方案走统一撤销栈，可一键撤销、可调强度、可存历史重放。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
