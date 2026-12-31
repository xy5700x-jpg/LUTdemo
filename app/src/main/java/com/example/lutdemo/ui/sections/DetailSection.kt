package com.example.lutdemo.ui.sections

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「细节」分页：锐化、清晰度、去雾、降噪。
 * 全部为纯本地空间滤波（可分离盒式模糊 + 边缘保持），不依赖任何图像 SDK。
 */
@Composable
fun DetailSection(state: EditorUiState, viewModel: EditorViewModel) {
    val detail = state.params.detail
    SectionCard(title = "细节") {
        AdjustSlider(
            label = "锐化",
            value = detail.sharpen,
            valueRange = 0f..100f,
            defaultValue = 0f,
            onChange = { v -> viewModel.updateDetail { it.copy(sharpen = v) } }
        )
        AdjustSlider(
            label = "清晰度",
            value = detail.clarity,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { v -> viewModel.updateDetail { it.copy(clarity = v) } }
        )
        AdjustSlider(
            label = "纹理",
            value = detail.texture,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { v -> viewModel.updateDetail { it.copy(texture = v) } }
        )
        AdjustSlider(
            label = "去雾",
            value = detail.dehaze,
            valueRange = -100f..100f,
            defaultValue = 0f,
            onChange = { v -> viewModel.updateDetail { it.copy(dehaze = v) } }
        )
        AdjustSlider(
            label = "降噪",
            value = detail.denoise,
            valueRange = 0f..100f,
            defaultValue = 0f,
            onChange = { v -> viewModel.updateDetail { it.copy(denoise = v) } }
        )
        Text(
            text = "锐化 = USM 小半径反差增强；清晰度 = 中灰加权的局部对比度；纹理 = 高频细纹反差（与清晰度分离）；" +
                "去雾用暗通道近似（负值加雾）；降噪是边缘保持的 3×3 平滑。" +
                "模糊半径按画面短边比例换算，预览与导出观感一致。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
