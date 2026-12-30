package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.lut.BuiltInLuts
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.LutGallery
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.roundToInt

/**
 * 「LUT」分页：内置风格画廊（分类筛选 + 网格缩略图）、LUT 强度、从文件导入。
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
            originalThumb = state.lutOriginalThumb,
            selectedPath = state.params.lutPath,
            onSelect = { preview -> viewModel.applyLut(preview.path) },
            onClear = viewModel::clearLut
        )
        val lutName = state.lutName
        if (lutName != null) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "当前风格：$lutName",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                state.lutSubtitle?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Text(
                text = "未套用 LUT（点上方缩略图立即预览；第一格「原图」可取消）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
            text = "内置 ${BuiltInLuts.ALL.size} 个风格，分胶片 / 电影 / 日系 / 氛围 / 黑白 五类；" +
                "缩略图用当前照片实时套用对应 LUT 生成。" +
                "3D LUT 用三线性插值逐像素映射颜色（按强度与原图线性混合），" +
                "支持标准 .cube（TITLE / LUT_3D_SIZE / DOMAIN_MIN/MAX / # 注释）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
