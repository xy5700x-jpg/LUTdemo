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
import com.example.lutdemo.core.params.Snapshot
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「预设」分页：内置风格配方、参考图追色、命名快照、
 * 我的预设（保存 / 载入 / JSON 导入导出）以及 zip 分享包。
 */
@Composable
fun PresetsSection(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onImportPreset: () -> Unit,
    onExportPreset: () -> Unit,
    onPickReference: () -> Unit,
    onExportBundle: () -> Unit,
    onImportBundle: () -> Unit,
    onBatchSnapshot: (Snapshot) -> Unit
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
                "点一下直接套用（保留当前水印、画框与裁剪），之后仍可逐项微调。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(title = "参考图追色") {
        OutlinedButton(
            onClick = onPickReference,
            enabled = !state.referenceBusy && state.imageUri != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.referenceBusy) "正在分析参考图…" else "选择参考图，自动追色")
        }
        Text(
            text = "挑一张喜欢的照片：程序会统计它的明暗、色偏、对比度与饱和度，" +
                "自动算出当前图的曝光 / 色温 / 色调 / 对比度 / 饱和度并套用，可继续微调或撤销。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(title = "命名快照") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = viewModel::addSnapshot, modifier = Modifier.weight(1f)) {
                Text("保存当前为快照")
            }
        }
        if (state.snapshots.isEmpty()) {
            Text(
                text = "还没有快照。调出满意的效果后点一下保存，之后可以一键回到这个状态，也可以把某个快照批量套到多张图上。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            state.snapshots.forEach { snapshot ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = snapshot.name,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.applySnapshot(snapshot) }) { Text("套用") }
                    TextButton(onClick = { onBatchSnapshot(snapshot) }) { Text("批量") }
                    TextButton(onClick = { viewModel.deleteSnapshot(snapshot.createdAt) }) { Text("删除") }
                }
            }
        }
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
            TextButton(onClick = onExportPreset) { Text("导出预设 JSON") }
            TextButton(onClick = onImportPreset) { Text("导入预设 JSON") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = onExportBundle) { Text("导出分享包 zip") }
            TextButton(onClick = onImportBundle) { Text("导入分享包 zip") }
        }
        Text(
            text = "预设 JSON 只含参数；分享包 zip 会把当前 LUT 一起打进去，" +
                "对方导入后即可完整还原（含局部蒙版、细节、胶片、画框、修复点等全部设置）。",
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
