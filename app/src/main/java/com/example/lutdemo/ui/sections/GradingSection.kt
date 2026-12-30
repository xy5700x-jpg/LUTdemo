package com.example.lutdemo.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.SplitTone
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.roundToInt

/** 色彩分级的三个影调范围 */
enum class GradeTone(val label: String) {
    SHADOWS("阴影"), MIDTONES("中间调"), HIGHLIGHTS("高光")
}

/**
 * 「分级」分页：给阴影 / 中间调 / 高光分别着色（分离色调），外加整体平衡。
 */
@Composable
fun GradingSection(state: EditorUiState, viewModel: EditorViewModel) {
    var tone by remember { mutableStateOf(GradeTone.SHADOWS) }
    val grading = state.params.colorGrading
    val current = when (tone) {
        GradeTone.SHADOWS -> grading.shadows
        GradeTone.MIDTONES -> grading.midtones
        GradeTone.HIGHLIGHTS -> grading.highlights
    }

    fun updateTone(block: (SplitTone) -> SplitTone) {
        viewModel.updateColorGrading { g ->
            when (tone) {
                GradeTone.SHADOWS -> g.copy(shadows = block(g.shadows))
                GradeTone.MIDTONES -> g.copy(midtones = block(g.midtones))
                GradeTone.HIGHLIGHTS -> g.copy(highlights = block(g.highlights))
            }
        }
    }

    SectionCard(title = "色彩分级") {
        ChipSelector(
            options = GradeTone.entries.map { it to it.label },
            selected = tone,
            onSelect = { tone = it }
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (current.saturation > 0f) Color(hsvColor(current.hue)) else Color(0xFF666666))
            )
            Text(
                text = if (current.saturation > 0f) {
                    "当前着色：色相 ${current.hue.roundToInt()}° · 饱和度 ${current.saturation.roundToInt()}%"
                } else {
                    "当前不着色"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        AdjustSlider(
            label = "${tone.label} · 色相",
            value = current.hue,
            valueRange = 0f..360f,
            valueText = "${current.hue.roundToInt()}°",
            onChange = { value -> updateTone { it.copy(hue = value) } }
        )
        AdjustSlider(
            label = "${tone.label} · 饱和度",
            value = current.saturation,
            valueRange = 0f..100f,
            onChange = { value -> updateTone { it.copy(saturation = value) } }
        )
        AdjustSlider(
            label = "平衡（偏阴影 ←→ 偏高光）",
            value = grading.balance,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateColorGrading { it.copy(balance = value) } }
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { viewModel.updateColorGrading { ColorGrading() } }) {
                Text("重置分级")
            }
        }
        Text(
            text = "电影感的核心：给阴影加青、高光加橙，让画面在不同亮度层呈现冷暖对比；" +
                "平衡控制阴影 / 高光的分界点。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 色相 → ARGB 颜色（纯色相，饱和与明度拉满） */
private fun hsvColor(hue: Float): Int =
    android.graphics.Color.HSVToColor(floatArrayOf(((hue % 360f) + 360f) % 360f, 1f, 1f))
