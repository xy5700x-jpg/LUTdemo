package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard

/** 「修复」分页：本地克隆修复笔（点按画面修复污点 / 小杂物） */
@Composable
fun HealSection(state: EditorUiState, viewModel: EditorViewModel) {
    val spots = state.params.healSpots
    SectionCard(title = "修复笔") {
        FilterChip(
            selected = state.healMode,
            onClick = viewModel::toggleHealMode,
            label = { Text(if (state.healMode) "修复模式已开启：点画面污点（进行中）" else "开启修复模式（点画面污点）") }
        )
        AdjustSlider(
            label = "修复半径",
            value = state.healRadiusPercent,
            valueRange = 0.5f..15f,
            valueText = String.format(java.util.Locale.US, "%.1f%%", state.healRadiusPercent),
            onChange = { v -> viewModel.setHealRadius(v) }
        )
        Text(
            text = "已修复 ${spots.size} 处",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
        if (spots.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = viewModel::removeLastHeal, modifier = Modifier.weight(1f)) {
                    Text("撤销上一个")
                }
                OutlinedButton(onClick = viewModel::clearHeal, modifier = Modifier.weight(1f)) {
                    Text("全部清除")
                }
            }
        }
        Text(
            text = "在画面上点一下污点：会自动从旁边 2.6 倍半径处取样并羽化覆盖（克隆修复）。" +
                "修复基于源图坐标，之后再做裁剪 / 旋转也会跟着对齐；可以随时撤销或重新点。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
