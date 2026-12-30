package com.example.lutdemo.ui.sections

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.LutGallery
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.roundToInt

/**
 * 「LUT」分页：内置风格缩略图画廊、LUT 强度、文件导入。
 */
@Composable
fun LutSection(
    state: EditorUiState,
    onImportLut: () -> Unit,
    viewModel: EditorViewModel
) {
    SectionCard(title = "风格 / 3D LUT") {
        LutGallery(
            previews = state.lutPreviews,
            selectedPath = state.params.lutPath,
            onSelect = { preview -> viewModel.applyLut(preview.path) },
            onClear = viewModel::clearLut
        )
        Text(
            text = state.lutName ?: "未套用 LUT（点上方缩略图即可预览效果）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.params.lutPath != null) {
            AdjustSlider(
                label = "LUT 强度",
                value = state.params.lutStrength * 100f,
                valueRange = 0f..100f,
                valueText = "${(state.params.lutStrength * 100).roundToInt()}%",
                onChange = { viewModel.setLutStrength(it / 100f) }
            )
        }
        TextButton(onClick = onImportLut) { Text("从文件导入 .cube") }
        Text(
            text = "3D LUT 用三线性插值逐像素映射颜色（按强度与原图线性混合），" +
                "支持标准 .cube（TITLE / LUT_3D_SIZE / DOMAIN_MIN/MAX / # 注释）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
