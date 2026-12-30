package com.example.lutdemo.ui.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.params.Recipes
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「预设」分页：内置风格配方（一键完整风格）+ 我的预设（JSON 保存 / 导入导出）。
 */
@Composable
fun PresetsSection(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onImportPreset: () -> Unit,
    onExportPreset: () -> Unit
) {
    SectionCard(title = "风格配方") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Recipes.BUILT_IN.forEach { recipe ->
                Surface(
                    modifier = Modifier
                        .width(136.dp)
                        .clickable { viewModel.applyRecipe(recipe) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = recipe.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = recipe.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Text(
            text = "配方 = LUT + 光效 + 曲线 + 色彩分级 + 颗粒 的完整组合；" +
                "点一下直接套用（保留当前水印与旋转），之后仍可逐项微调。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(title = "我的预设") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = viewModel::savePreset, modifier = Modifier.weight(1f)) {
                Text("保存当前")
            }
            OutlinedButton(onClick = viewModel::loadPreset, modifier = Modifier.weight(1f)) {
                Text("载入上次")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = onExportPreset) { Text("导出预设文件") }
            TextButton(onClick = onImportPreset) { Text("导入预设文件") }
        }
        Text(
            text = "预设以 JSON 保存（含 LUT 路径、光效、曲线、混色、分级、颗粒、几何、水印），" +
                "可导出到文件分享给别的设备；LUT 文件本身需要两边都有，否则对应 LUT 会被忽略。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.params.hasNoColorEdits) {
            Text(
                text = "当前还没有任何调色改动",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
