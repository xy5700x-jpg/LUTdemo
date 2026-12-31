package com.example.lutdemo.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.lut.BuiltInLuts
import com.example.lutdemo.ui.LutPreview

/**
 * 内置风格画廊：按分类筛选 + 四列网格缩略图，每张缩略图已经套好对应 LUT。
 * 第一格固定为「原图」，用于取消 LUT。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LutGallery(
    previews: List<LutPreview>,
    selectedPath: String?,
    onSelect: (LutPreview) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    originalThumb: android.graphics.Bitmap? = null,
    favorites: Set<String> = emptySet(),
    onToggleFavorite: ((LutPreview) -> Unit)? = null
) {
    var selectedGroup by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = remember(previews) {
        val present = previews.map { it.group }.filter { it.isNotBlank() }.distinct()
        val known = BuiltInLuts.GROUPS.filter { it in present }
        (known + present.filterNot { it in known }).distinct()
    }
    // 列表刷新后所选分类可能已不存在，此时回退到「全部」
    val activeGroup = selectedGroup?.takeIf { it in groups }
    val visible = if (activeGroup == null) previews else previews.filter { it.group == activeGroup }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (groups.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = activeGroup == null,
                    onClick = { selectedGroup = null },
                    label = { Text("全部") }
                )
                groups.forEach { group ->
                    FilterChip(
                        selected = activeGroup == group,
                        onClick = { selectedGroup = group },
                        label = { Text(group) }
                    )
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 4
        ) {
            LutThumb(
                title = "原图",
                bitmap = originalThumb,
                selected = selectedPath == null,
                onClick = onClear
            )
            visible.forEach { preview ->
                LutThumb(
                    title = preview.name,
                    bitmap = preview.thumb,
                    selected = preview.path == selectedPath,
                    onClick = { onSelect(preview) },
                    favorite = preview.id in favorites,
                    onToggleFavorite = onToggleFavorite?.let { { it(preview) } }
                )
            }
        }
    }
}

/** 单张缩略图（含选中描边与名称） */
@Composable
private fun LutThumb(
    title: String,
    bitmap: android.graphics.Bitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .width(68.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1B1F24))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color(0x22000000),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            if (onToggleFavorite != null) {
                Text(
                    text = if (favorite) "\u2605" else "\u2606",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (favorite) Color(0xFFFFC107) else Color(0xCCFFFFFF),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 4.dp)
                        .clickable(onClick = onToggleFavorite)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
