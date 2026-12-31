package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.lut.BuiltInLuts
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.LutGallery
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.roundToInt

/** LUT 画廊排序方式 */
private enum class LutSort(val label: String) {
    DEFAULT("默认"),
    RECENT("最近使用"),
    FAVORITE("收藏优先")
}

/**
 * 「LUT」分页：内置风格画廊（搜索 / 收藏 / 排序 / 分类筛选 + 网格缩略图）、LUT 强度、
 * 从文件导入、以及把当前调色导出为 .cube。
 */
@Composable
fun LutSection(
    state: EditorUiState,
    onImportLut: () -> Unit,
    viewModel: EditorViewModel,
    onExportCube: () -> Unit = {}
) {
    SectionCard(title = "风格 / 3D LUT") {
        var query by rememberSaveable { mutableStateOf("") }
        var onlyFavorites by rememberSaveable { mutableStateOf(false) }
        var sort by rememberSaveable { mutableStateOf(LutSort.DEFAULT) }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("搜索风格（名称 / 说明）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = onlyFavorites,
                onClick = { onlyFavorites = !onlyFavorites },
                label = { Text("只看收藏（${state.favoriteLutIds.size}）") }
            )
            LutSort.entries.forEach { option ->
                FilterChip(
                    selected = sort == option,
                    onClick = { sort = option },
                    label = { Text(option.label) }
                )
            }
        }

        val visible = remember(state.lutPreviews, query, onlyFavorites, sort, state.recentLutIds, state.favoriteLutIds) {
            val q = query.trim()
            var list = state.lutPreviews.filter { item ->
                (q.isEmpty() || item.name.contains(q, ignoreCase = true) || item.subtitle.contains(q, ignoreCase = true)) &&
                    (!onlyFavorites || item.id in state.favoriteLutIds)
            }
            list = when (sort) {
                LutSort.DEFAULT -> list
                LutSort.RECENT -> {
                    val order = state.recentLutIds.withIndex().associate { it.value to it.index }
                    list.sortedBy { order[it.id] ?: Int.MAX_VALUE }
                }
                LutSort.FAVORITE -> list.sortedBy { if (it.id in state.favoriteLutIds) 0 else 1 }
            }
            list
        }

        LutGallery(
            previews = visible,
            originalThumb = state.lutOriginalThumb,
            selectedPath = state.params.lutPath,
            onSelect = { preview -> viewModel.applyLut(preview.path, preview.id) },
            onClear = viewModel::clearLut,
            favorites = state.favoriteLutIds,
            onToggleFavorite = { preview -> viewModel.toggleLutFavorite(preview.id) }
        )
        if (visible.isEmpty()) {
            Text(
                text = if (onlyFavorites && state.favoriteLutIds.isEmpty()) "还没有收藏：点缩略图右上角的星标收藏" else "没有匹配的风格",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onImportLut, modifier = Modifier.weight(1f)) {
                Text("从文件导入 .cube")
            }
            OutlinedButton(onClick = onExportCube, modifier = Modifier.weight(1f)) {
                Text("导出当前调色为 .cube")
            }
        }
        Text(
            text = "内置 ${BuiltInLuts.ALL.size} 个风格，分胶片 / 电影 / 日系 / 氛围 / 黑白 五类；" +
                "缩略图用当前照片实时套用对应 LUT 生成，星标可收藏，可按最近使用排序。" +
                "「导出当前调色为 .cube」会把当前的 LUT + 光效 + 曲线 + 混色 + 分级烘焙成 33³ 3D LUT（空间类效果不参与），" +
                "可直接导入剪映 / 达芬奇 / Photoshop 复用。3D LUT 用三线性插值逐像素映射颜色，" +
                "支持标准 .cube（TITLE / LUT_3D_SIZE / DOMAIN_MIN/MAX / # 注释）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
