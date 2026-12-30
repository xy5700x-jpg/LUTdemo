package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ColorDotSelector
import com.example.lutdemo.ui.components.SectionCard

/** 「画框」分页：留白画框（拍立得 / 白边）与底部 EXIF 参数文字 */
@Composable
fun FrameSection(state: EditorUiState, viewModel: EditorViewModel) {
    val frame = state.params.frame
    SectionCard(title = "留白画框") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Switch(
                checked = frame.enabled,
                onCheckedChange = { enabled -> viewModel.updateFrame { it.copy(enabled = enabled) } }
            )
            Text(
                text = if (frame.enabled) "画框已开启" else "画框已关闭",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        if (frame.enabled) {
            AdjustSlider(
                label = "边框宽度",
                value = frame.borderPercent,
                valueRange = 0f..20f,
                valueText = "${frame.borderPercent.toInt()}%",
                onChange = { v -> viewModel.updateFrame { it.copy(borderPercent = v) } }
            )
            Text("画框颜色", style = MaterialTheme.typography.bodySmall)
            ColorDotSelector(
                colors = listOf(0xFFFFFFFF.toInt(), 0xFFF5EFE6.toInt(), 0xFF111111.toInt(), 0xFF8C7B6B.toInt()),
                selected = frame.color,
                onSelect = { color -> viewModel.updateFrame { it.copy(color = color) } }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Switch(
                    checked = frame.caption,
                    onCheckedChange = { on -> viewModel.updateFrame { it.copy(caption = on) } }
                )
                Text(
                    text = "底部写入 EXIF 参数",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            if (frame.caption) {
                AdjustSlider(
                    label = "底部留白",
                    value = frame.captionPercent,
                    valueRange = 0f..20f,
                    valueText = "${frame.captionPercent.toInt()}%",
                    onChange = { v -> viewModel.updateFrame { it.copy(captionPercent = v) } }
                )
                AdjustSlider(
                    label = "参数文字大小",
                    value = frame.captionSizePercent,
                    valueRange = 0.8f..6f,
                    valueText = String.format(java.util.Locale.US, "%.1f%%", frame.captionSizePercent),
                    onChange = { v -> viewModel.updateFrame { it.copy(captionSizePercent = v) } }
                )
                OutlinedTextField(
                    value = frame.captionTemplate,
                    onValueChange = { text -> viewModel.updateFrame { it.copy(captionTemplate = text) } },
                    label = { Text("参数文字模板") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("文字颜色", style = MaterialTheme.typography.bodySmall)
                ColorDotSelector(
                    colors = listOf(0xFF333333.toInt(), 0xFFFFFFFF.toInt(), 0xFF8C8C8C.toInt(), 0xFF1F6FEB.toInt()),
                    selected = frame.captionColor,
                    onSelect = { color -> viewModel.updateFrame { it.copy(captionColor = color) } }
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "占位符：{model} {make} {lens} {aperture} {shutter} {iso} {focal} {date}，" +
                            "用 | 分段；缺少的字段会自动省略。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "画框与文字都按短边百分比排版，预览与导出原图比例一致；" +
                    "导出时画框会扩大最终画布尺寸。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "开启后在画面四周加留白，并可在底部印上机型 / 光圈 / 快门 / ISO 等拍摄参数，像拍立得或作品集留白。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
