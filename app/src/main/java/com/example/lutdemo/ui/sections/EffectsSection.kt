package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.params.Geometry
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「效果」分页：颗粒（强度 / 大小）与暗角。
 * 旋转 / 翻转 / 裁剪 / 拉直等几何操作在「裁剪」分页。
 */
@Composable
fun EffectsSection(state: EditorUiState, viewModel: EditorViewModel) {
    val adj = state.params.adjustments
    val geometry = state.params.geometry

    SectionCard(title = "胶片质感") {
        AdjustSlider(
            label = "颗粒强度",
            value = adj.grain,
            valueRange = 0f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(grain = value) } }
        )
        AdjustSlider(
            label = "颗粒大小",
            value = adj.grainSize,
            valueRange = 0f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(grainSize = value) } }
        )
        AdjustSlider(
            label = "暗角",
            value = adj.vignette,
            valueRange = 0f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(vignette = value) } }
        )
        Text(
            text = "颗粒由确定性噪声生成（同一张图重复导出结果一致），大小按画面短边比例换算，" +
                "预览与导出原图的颗粒粗细保持一致。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (!geometry.isIdentity) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "当前已有裁剪 / 旋转 / 拉直设置，可在「裁剪」分页查看与调整。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            androidx.compose.material3.TextButton(
                onClick = { viewModel.updateGeometry { Geometry() } }
            ) { Text("复位几何") }
        }
    }
}
