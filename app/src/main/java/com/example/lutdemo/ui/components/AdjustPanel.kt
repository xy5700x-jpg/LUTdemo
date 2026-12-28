package com.example.lutdemo.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.ui.theme.Ld
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 「调色」面板：6 个基础参数 + LUT 强度。
 *
 * 参数值变化不会立刻触发重渲染，由 ViewModel 做 100ms 防抖后再算。
 */
@Composable
fun AdjustPanel(
    adjustments: Adjustments,
    hasLut: Boolean,
    lutStrength: Float,
    onChange: (Adjustments) -> Unit,
    onStrength: (Float) -> Unit,
    onReset: () -> Unit,
    onImportLut: () -> Unit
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
        Spacer(Modifier.height(4.dp))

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

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "从文件导入 .cube",
                fontSize = 11.sp,
                color = Ld.Dim,
                modifier = Modifier
                    .clickable { onImportLut() }
                    .padding(10.dp)
            )
        }
    }
}
