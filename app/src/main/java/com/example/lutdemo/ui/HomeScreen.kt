package com.example.lutdemo.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.ui.components.LdIcon
import com.example.lutdemo.ui.components.LdIconKind
import com.example.lutdemo.ui.theme.Ld

/**
 * 首页：品牌 + 导入入口 + 最近编辑网格。
 *
 * 没有照片时也保持克制：一个大按钮 + 三条能力标签，不做多余的运营位。
 */
@Composable
fun HomeScreen(
    state: EditorUiState,
    onImport: () -> Unit,
    onOpenRecent: (RecentEdit) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Ld.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(top = 28.dp, bottom = 26.dp)
    ) {
        // 品牌
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "LUTdemo",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                color = Ld.Txt
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = "FILM LAB",
                fontSize = 10.sp,
                letterSpacing = 2.2.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ld.Accent,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "导入照片 · 套用胶片风格 · 一键导出原画质",
            fontSize = 12.5.sp,
            color = Ld.Dim
        )

        Spacer(Modifier.height(26.dp))
        ImportCard(onImport = onImport)

        Spacer(Modifier.height(30.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "最近编辑",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFD8D8DE)
            )
            Text(
                text = if (state.recent.isEmpty()) "" else "${state.recent.size} 张",
                fontSize = 11.sp,
                color = Ld.Dim2
            )
        }
        Spacer(Modifier.height(13.dp))

        if (state.recent.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Ld.Card)
                    .border(1.dp, Ld.Line, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "导入第一张照片后，这里会出现编辑记录",
                    fontSize = 11.5.sp,
                    color = Ld.Dim2
                )
            }
        } else {
            state.recent.chunked(2).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { item ->
                        RecentTile(
                            item = item,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenRecent(item) }
                        )
                    }
                    // 奇数个时补一个空位，保证左右等宽
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CapabilityChip("7 款内置胶片风格")
            CapabilityChip("EXIF 参数水印")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CapabilityChip("AI 一键修图")
            CapabilityChip("导出保留原图分辨率")
        }

        Spacer(Modifier.height(26.dp))
        Text(
            text = "AI Key 设置",
            fontSize = 11.sp,
            color = Ld.Dim2,
            modifier = Modifier
                .clickable { onOpenSettings() }
                .padding(vertical = 6.dp)
        )
    }
}

/** 大号的导入卡片（暖金渐变 + 光斑） */
@Composable
private fun ImportCard(onImport: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1E1A13), Color(0xFF17171C), Color(0xFF141419))
                )
            )
            .border(1.dp, Color(0x38E4B04E), RoundedCornerShape(22.dp))
            .clickable { onImport() }
    ) {
        // 右上角光斑：让卡片不死板
        Box(
            modifier = Modifier
                .size(150.dp)
                .align(Alignment.TopEnd)
                .background(
                    brush = Brush.radialGradient(
                        listOf(Color(0x4DE4B04E), Color.Transparent)
                    ),
                    shape = CircleShape
                )
        )
        Row(
            modifier = Modifier.padding(22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0x42E4B04E), Color(0x0FE4B04E))
                        )
                    )
                    .border(1.dp, Color(0x4DE4B04E), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                LdIcon(LdIconKind.IMAGE, size = 22.dp, color = Ld.Accent, stroke = 1.7.dp)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    text = "导入照片",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ld.Txt
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "支持 JPG / PNG / HEIC · 保留原始分辨率",
                    fontSize = 11.5.sp,
                    color = Ld.Dim
                )
            }
        }
    }
}

/** 最近编辑的方形缩略图 */
@Composable
private fun RecentTile(
    item: RecentEdit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(Ld.Card)
            .clickable { onClick() }
    ) {
        val thumb = item.thumb
        if (thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        // 底部压暗，保证文件名可读
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Transparent, Color(0xCC000000))
                    )
                )
        )
        Text(
            text = item.name,
            fontSize = 10.5.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(9.dp)
        )
    }
}

/** 能力标签 */
@Composable
private fun CapabilityChip(text: String) {
    Text(
        text = text,
        fontSize = 10.5.sp,
        color = Ld.Dim,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(Color(0x05FFFFFF))
            .border(1.dp, Ld.Line, RoundedCornerShape(99.dp))
            .padding(horizontal = 11.dp, vertical = 6.dp)
    )
}
