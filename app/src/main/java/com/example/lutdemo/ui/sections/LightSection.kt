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
import java.util.Locale

/**
 * 「光效」分页：曝光、对比度、高光、阴影、白色色阶、黑色色阶、亮度。
 * 对应 Lightroom 的「光线」面板。
 */
@Composable
fun LightSection(state: EditorUiState, viewModel: EditorViewModel) {
    val adj = state.params.adjustments
    SectionCard(title = "光效") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = viewModel::autoTone, modifier = Modifier.fillMaxWidth()) {
                Text("自动校色（曝光 / 对比 / 黑白场 / 白平衡）")
            }
        }
        Text(
            text = "自动校色只用水印前原图的直方图统计：中位亮度定曝光、0.5% / 99.5% 分位定黑白场、" +
                "中间调均值定白平衡；结果可直接撤销或继续手动微调。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AdjustSlider(
            label = "曝光",
            value = adj.exposure,
            valueRange = -100f..100f,
            defaultValue = 0f,
            valueText = String.format(Locale.US, "%+.2f EV", adj.exposure / 100f * 2f),
            onChange = { value -> viewModel.updateAdjustments { it.copy(exposure = value) } }
        )
        AdjustSlider(
            label = "对比度",
            value = adj.contrast,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(contrast = value) } }
        )
        AdjustSlider(
            label = "高光",
            value = adj.highlights,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(highlights = value) } }
        )
        AdjustSlider(
            label = "阴影",
            value = adj.shadows,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(shadows = value) } }
        )
        AdjustSlider(
            label = "白色色阶",
            value = adj.whites,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(whites = value) } }
        )
        AdjustSlider(
            label = "黑色色阶",
            value = adj.blacks,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(blacks = value) } }
        )
        AdjustSlider(
            label = "亮度（旧版兼容）",
            value = adj.brightness,
            valueRange = -100f..100f,
            defaultValue = 0f,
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
