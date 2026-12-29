package com.example.lutdemo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.core.analyze.PhotoScore
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.ui.theme.Ld
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 「调色」面板：基础调色滑块 + LUT 强度，外加一键增强 / 体检评分 / 预设存取入口。
 *
 * 参数值变化不会立刻触发重渲染，由 ViewModel 做 100ms 防抖后再算。
 */
@Composable
fun AdjustPanel(
    adjustments: Adjustments,
    hasLut: Boolean,
    lutStrength: Float,
    score: PhotoScore?,
    analyzing: Boolean,
    onChange: (Adjustments) -> Unit,
    onStrength: (Float) -> Unit,
    onReset: () -> Unit,
    onImportLut: () -> Unit,
    onAutoEnhance: () -> Unit,
    onAnalyze: () -> Unit,
    onSavePreset: () -> Unit,
    onLoadPreset: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionLabel("基础调色")
            Spacer(Modifier.weight(1f))
            Text(
                text = "重置",
                fontSize = 10.5.sp,
                color = Ld.Accent,
                modifier = Modifier
                    .clickable { onReset() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(6.dp))

        // 传统算法动作：一键增强（直接套建议参数）/ 体检评分（只出分数）
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelActionButton(
                text = "一键增强",
                primary = true,
                loading = analyzing,
                modifier = Modifier.weight(1f),
                onClick = onAutoEnhance
            )
            PanelActionButton(
                text = "体检评分",
                primary = false,
                loading = analyzing,
                modifier = Modifier.weight(1f),
                onClick = onAnalyze
            )
        }

        if (score != null) {
            Spacer(Modifier.height(10.dp))
            ScoreCard(score)
        }

        SliderRow(
            label = "亮度",
            value = adjustments.brightness,
            range = -100f..100f,
            valueText = adjustments.brightness.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(brightness = it)) }
        )
        SliderRow(
            label = "对比度",
            value = adjustments.contrast,
            range = -100f..100f,
            valueText = adjustments.contrast.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(contrast = it)) }
        )
        SliderRow(
            label = "高光",
            value = adjustments.highlights,
            range = -100f..100f,
            valueText = adjustments.highlights.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(highlights = it)) }
        )
        SliderRow(
            label = "阴影",
            value = adjustments.shadows,
            range = -100f..100f,
            valueText = adjustments.shadows.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(shadows = it)) }
        )
        SliderRow(
            label = "白色色阶",
            value = adjustments.whites,
            range = -100f..100f,
            valueText = adjustments.whites.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(whites = it)) }
        )
        SliderRow(
            label = "黑色色阶",
            value = adjustments.blacks,
            range = -100f..100f,
            valueText = adjustments.blacks.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(blacks = it)) }
        )
        SliderRow(
            label = "饱和度",
            value = adjustments.saturation,
            range = -100f..100f,
            valueText = adjustments.saturation.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(saturation = it)) }
        )
        SliderRow(
            label = "色温",
            value = adjustments.temperature,
            range = -100f..100f,
            valueText = adjustments.temperature.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(temperature = it)) }
        )
        SliderRow(
            label = "色调",
            value = adjustments.tint,
            range = -100f..100f,
            valueText = adjustments.tint.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(tint = it)) }
        )
        SliderRow(
            label = "暗角",
            value = adjustments.vignette,
            range = 0f..100f,
            valueText = adjustments.vignette.roundToInt().toString(),
            onChange = { onChange(adjustments.copy(vignette = it)) }
        )

        if (hasLut) {
            SliderRow(
                label = "LUT 强度",
                value = lutStrength * 100f,
                range = 0f..100f,
                valueText = String.format(Locale.US, "%.0f%%", lutStrength * 100f),
                onChange = { onStrength(it / 100f) }
            )
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FooterLink("存为预设", onSavePreset)
            FooterLink("读取预设", onLoadPreset)
            FooterLink("导入 .cube", onImportLut)
        }
    }
}

/** 面板内并排的小操作按钮：primary 金色填充，次要为描边 */
@Composable
private fun PanelActionButton(
    text: String,
    primary: Boolean,
    loading: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (primary) Ld.AccentSoft else Color(0x0BFFFFFF)
    val border = if (primary) Ld.AccentLine else Ld.Line
    val fg = if (primary) Ld.Accent else Ld.Dim
    Box(
        modifier = modifier
            .height(38.dp)
            .border(1.dp, border, RoundedCornerShape(11.dp))
            .background(bg, RoundedCornerShape(11.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (loading) "分析中…" else text,
            fontSize = 11.5.sp,
            color = fg,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** 体检评分卡：总分 + 四项分项 + 弱项标签 */
@Composable
private fun ScoreCard(score: PhotoScore) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0x0AFFFFFF), RoundedCornerShape(14.dp))
            .border(1.dp, Ld.Line, RoundedCornerShape(14.dp))
            .padding(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("体检得分", fontSize = 11.sp, color = Ld.Dim)
            Spacer(Modifier.weight(1f))
            Text(
                text = score.overall.toString(),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = scoreColor(score.overall)
            )
            Text(" / 100", fontSize = 10.sp, color = Ld.Dim2)
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ScoreItem("曝光", score.exposure)
            ScoreItem("对比", score.contrast)
            ScoreItem("白平衡", score.whiteBalance)
            ScoreItem("清晰度", score.clarity)
        }
        if (score.weakPoints.isNotEmpty()) {
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                score.weakPoints.forEach { weak ->
                    Text(
                        text = weak,
                        fontSize = 9.5.sp,
                        color = Color(0xFF9C9CA6),
                        modifier = Modifier
                            .background(Color(0x0EFFFFFF), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreItem(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value.toString(),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = scoreColor(value)
        )
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 9.5.sp, color = Ld.Dim2)
    }
}

/** 分数配色：80+ 白，60–79 金，60 以下偏红 */
private fun scoreColor(value: Int): Color = when {
    value >= 80 -> Ld.Txt
    value >= 60 -> Ld.Accent
    else -> Color(0xFFFF6B6B)
}

/** 底部文字链接 */
@Composable
private fun FooterLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 10.5.sp,
        color = Ld.Dim,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 8.dp)
    )
}
