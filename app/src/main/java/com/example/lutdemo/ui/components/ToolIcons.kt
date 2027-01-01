package com.example.lutdemo.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lutdemo.ui.EditorTool

/** 每个工具分页的图标（material-icons-extended，全部为官方内置矢量，无网络依赖） */
fun EditorTool.icon(): ImageVector = when (this) {
    EditorTool.PRESETS -> Icons.Filled.Style
    EditorTool.LIGHT -> Icons.Filled.LightMode
    EditorTool.CURVE -> Icons.Filled.ShowChart
    EditorTool.COLOR -> Icons.Filled.Palette
    EditorTool.HSL -> Icons.Filled.InvertColors
    EditorTool.GRADING -> Icons.Filled.Gradient
    EditorTool.LOCAL -> Icons.Filled.Brush
    EditorTool.DETAIL -> Icons.Filled.Grain
    EditorTool.EFFECTS -> Icons.Filled.AutoFixHigh
    EditorTool.FILM -> Icons.Filled.Camera
    EditorTool.FRAME -> Icons.Filled.CropFree
    EditorTool.GEOMETRY -> Icons.Filled.Crop
    EditorTool.HEAL -> Icons.Filled.Healing
    EditorTool.LUT -> Icons.Filled.Apps
    EditorTool.WATERMARK -> Icons.Filled.TextFields
    EditorTool.AI -> Icons.Filled.AutoAwesome
}

/**
 * 工具分页栏：图标 + 短标签的全圆 pill，横向滚动。
 * 选中态颜色用 animateColorAsState 平滑过渡，按压有弹性缩放。
 */
@Composable
fun ToolTabBar(
    selected: EditorTool,
    onSelect: (EditorTool) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.58f))
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.8f), RoundedCornerShape(20.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 7.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EditorTool.entries.forEach { tool ->
            val isOn = tool == selected
            val bg by animateColorAsState(
                if (isOn) cs.primary.copy(alpha = 0.15f) else Color.Transparent,
                tween(220), label = "studioTabBg"
            )
            val fg by animateColorAsState(
                if (isOn) cs.primary else cs.onSurfaceVariant,
                tween(220), label = "studioTabFg"
            )
            val interactionSource = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .pressScale(interactionSource)
                    .clip(RoundedCornerShape(15.dp))
                    .background(bg)
                    .selectable(
                        selected = isOn,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelect(tool) }
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isOn) cs.primary.copy(alpha = 0.13f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        tool.icon(),
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = tool.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg
                )
            }
        }
    }
}
