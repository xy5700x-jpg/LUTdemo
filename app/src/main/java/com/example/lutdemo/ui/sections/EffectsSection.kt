package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.params.Geometry
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「效果」分页：颗粒（强度 / 大小）、暗角，以及非破坏性的旋转 / 翻转。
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

    SectionCard(title = "旋转与翻转") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.rotateCounterClockwise() } },
                modifier = Modifier.weight(1f)
            ) { Text("左转 90°") }
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.rotateClockwise() } },
                modifier = Modifier.weight(1f)
            ) { Text("右转 90°") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.toggleFlipHorizontal() } },
                modifier = Modifier.weight(1f)
            ) { Text(if (geometry.flipHorizontal) "取消水平翻转" else "水平翻转") }
            OutlinedButton(
                onClick = { viewModel.updateGeometry { it.toggleFlipVertical() } },
                modifier = Modifier.weight(1f)
            ) { Text(if (geometry.flipVertical) "取消垂直翻转" else "垂直翻转") }
        }
        if (!geometry.isIdentity) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("当前：旋转 ${geometry.rotation}°" +
                    (if (geometry.flipHorizontal) " · 水平翻转" else "") +
                    (if (geometry.flipVertical) " · 垂直翻转" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            TextButton(onClick = { viewModel.updateGeometry { Geometry() } }) { Text("复位几何") }
        }
        Text(
            text = "旋转与翻转是非破坏性的：只在预览和导出时应用，原图不会被修改；" +
                "水印位置会跟随旋转后的画面。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
