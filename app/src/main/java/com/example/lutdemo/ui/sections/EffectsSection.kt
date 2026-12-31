package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.example.lutdemo.core.params.Geometry
import com.example.lutdemo.core.params.LayerMode
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.roundToInt

/**
 * 「效果」分页：颗粒（强度 / 大小）与暗角。
 * 旋转 / 翻转 / 裁剪 / 拉直等几何操作在「裁剪」分页。
 */
@Composable
fun EffectsSection(state: EditorUiState, viewModel: EditorViewModel, onPickOverlay: () -> Unit = {}) {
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

    // 双重曝光 / 纹理叠加
    val overlay = state.params.overlay
    SectionCard(title = "双重曝光 / 纹理叠加") {
        if (overlay.imagePath == null) {
            OutlinedButton(onClick = onPickOverlay, modifier = Modifier.fillMaxWidth()) {
                Text("选择叠加图片（双重曝光素材 / 纸纹 / 漏光 PNG）")
            }
        } else {
            ChipSelector(
                options = LayerMode.entries.map { it to it.label },
                selected = overlay.mode,
                onSelect = { mode -> viewModel.updateOverlay { it.copy(mode = mode) } }
            )
            AdjustSlider(
                label = "不透明度",
                value = overlay.opacity,
                valueRange = 0f..100f,
                valueText = "${overlay.opacity.roundToInt()}%",
                onChange = { v -> viewModel.updateOverlay { it.copy(opacity = v) } }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPickOverlay) { Text("更换叠加图") }
                TextButton(onClick = viewModel::clearOverlay) { Text("移除叠加") }
            }
            Text(
                text = "当前叠加图：${overlay.imagePath.substringAfterLast('/')}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = "叠加图按 cover 方式等比铺满并居中裁切，按所选混合模式逐像素混合后按不透明度回混。" +
                "常用：柔光 / 滤色叠纸纹或漏光，滤色叠星空做双重曝光，正片叠底压暗部。",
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
