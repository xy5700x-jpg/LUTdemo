package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard
import java.util.Locale

/**
 * 「光效」分页：曝光、对比度、高光、阴影、白色色阶、黑色色阶、亮度。
 * 对应 Lightroom 的「光线」面板。
 */
@Composable
fun LightSection(state: EditorUiState, viewModel: EditorViewModel) {
    val adj = state.params.adjustments
    SectionCard(title = "光效") {
        AdjustSlider(
            label = "曝光",
            value = adj.exposure,
            valueRange = -100f..100f,
            valueText = String.format(Locale.US, "%+.2f EV", adj.exposure / 100f * 2f),
            onChange = { value -> viewModel.updateAdjustments { it.copy(exposure = value) } }
        )
        AdjustSlider(
            label = "对比度",
            value = adj.contrast,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(contrast = value) } }
        )
        AdjustSlider(
            label = "高光",
            value = adj.highlights,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(highlights = value) } }
        )
        AdjustSlider(
            label = "阴影",
            value = adj.shadows,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(shadows = value) } }
        )
        AdjustSlider(
            label = "白色色阶",
            value = adj.whites,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(whites = value) } }
        )
        AdjustSlider(
            label = "黑色色阶",
            value = adj.blacks,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(blacks = value) } }
        )
        AdjustSlider(
            label = "亮度（旧版兼容）",
            value = adj.brightness,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(brightness = value) } }
        )
        Text(
            text = "曝光是乘法增益（±2 EV），会整体提亮/压暗；" +
                "高光只影响亮部、阴影只影响暗部，互不干扰，适合救回死白与死黑。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
