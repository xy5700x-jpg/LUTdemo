package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「混色」分页：八个色系分别调色相 / 饱和度 / 明度（Lightroom 的「颜色混合」）。
 */
@Composable
fun HslSection(state: EditorUiState, viewModel: EditorViewModel) {
    var selected by remember { mutableStateOf(HslColor.RED) }
    val band = state.params.hsl.band(selected)

    SectionCard(title = "混色（HSL）") {
        ChipSelector(
            options = HslColor.entries.map { it to it.label },
            selected = selected,
            onSelect = { selected = it }
        )
        AdjustSlider(
            label = "${selected.label}色 · 色相",
            value = band.hue,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateHsl(selected) { it.copy(hue = value) } }
        )
        AdjustSlider(
            label = "${selected.label}色 · 饱和度",
            value = band.saturation,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateHsl(selected) { it.copy(saturation = value) } }
        )
        AdjustSlider(
            label = "${selected.label}色 · 明度",
            value = band.luminance,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateHsl(selected) { it.copy(luminance = value) } }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TextButton(onClick = { viewModel.updateHsl(selected) { HslBand() } }) {
                Text("重置${selected.label}色")
            }
            TextButton(onClick = viewModel::resetHsl) { Text("全部重置") }
        }
        Text(
            text = "每个滑块只影响对应色相附近的像素，相邻色系平滑过渡；" +
                "例如红色色相 +30 会让偏橙，蓝色饱和度 -100 会让天空变灰。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
