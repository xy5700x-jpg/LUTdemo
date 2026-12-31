package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「颜色」分页：色温、色调、自然饱和度、饱和度 + 白平衡吸管。
 */
@Composable
fun ColorSection(state: EditorUiState, viewModel: EditorViewModel) {
    val adj = state.params.adjustments
    SectionCard(title = "颜色") {
        AdjustSlider(
            label = "色温（冷 ←→ 暖）",
            value = adj.temperature,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(temperature = value) } }
        )
        AdjustSlider(
            label = "色调（绿 ←→ 品红）",
            value = adj.tint,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(tint = value) } }
        )
        AdjustSlider(
            label = "自然饱和度",
            value = adj.vibrance,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(vibrance = value) } }
        )
        AdjustSlider(
            label = "饱和度",
            value = adj.saturation,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(saturation = value) } }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = viewModel::toggleEyedropper) {
                Text(if (state.eyedropperActive) "退出吸管" else "白平衡吸管")
            }
            OutlinedButton(onClick = {
                viewModel.updateAdjustments { it.copy(temperature = 0f, tint = 0f) }
            }) {
                Text("复位白平衡")
            }
        }
        Text(
            text = "自然饱和度优先提升低饱和区域、保护已经很艳的颜色（适合人像肤色）；" +
                "吸管：开启后点预览画面里的中性灰 / 白墙，会自动反推色温与色调。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
