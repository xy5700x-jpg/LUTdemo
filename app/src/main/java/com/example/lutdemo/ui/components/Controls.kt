package com.example.lutdemo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 带标题的分组卡片：实色卡底 + 细描边 + 18dp 圆角（设计稿卡片体系）。
 */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

/**
 * 「标签 + 数值」+ 滑块的组合控件（专业版）。
 *
 * 交互增强：
 * - 点右侧数值 → 弹出精确输入框，可直接键入目标值（自动夹取到 [valueRange]）
 * - 提供 [defaultValue] 且当前偏离默认时，数值左侧出现「↺」一键归零
 * - 双击标签也可归零（power user 快捷手势）
 *
 * @param valueText    右侧显示的数值文本
 * @param defaultValue 该参数的默认值；为 null 时不提供归零入口（保持旧行为）
 */
@Composable
fun AdjustSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    valueText: String = formatValue(value),
    defaultValue: Float? = null
) {
    var showInput by remember { mutableStateOf(false) }
    val offDefault = defaultValue != null && kotlin.math.abs(value - defaultValue) > 0.001f

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(defaultValue) {
                        if (defaultValue != null) {
                            detectTapGestures(onDoubleTap = { onChange(defaultValue) })
                        }
                    }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (offDefault) {
                    Text(
                        text = "↺",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clickable { onChange(defaultValue!!) }
                            .padding(horizontal = 6.dp)
                            .semantics { contentDescription = "重置$label" }
                    )
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { showInput = true }
                        .padding(horizontal = 2.dp)
                        .semantics { contentDescription = "$label 当前 $valueText，点击精确输入" }
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = valueRange,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                activeTickColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            )
        )
    }

    if (showInput) {
        NumericInputDialog(
            title = label,
            initial = value,
            valueRange = valueRange,
            onDismiss = { showInput = false },
            onConfirm = { v ->
                showInput = false
                onChange(v)
            }
        )
    }
}

/**
 * 精确数值输入对话框：键入目标值，确认后夹取到 [valueRange]。
 * 输入非法时确认按钮禁用，避免把脏值写进参数。
 */
@Composable
fun NumericInputDialog(
    title: String,
    initial: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit
) {
    var text by remember { mutableStateOf(formatValue(initial)) }
    val parsed = text.trim().replace(',', '.').toFloatOrNull()
    val valid = parsed != null && parsed.isFinite()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("数值") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    isError = text.isNotBlank() && !valid,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "范围 ${formatValue(valueRange.start)} ~ ${formatValue(valueRange.endInclusive)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let { onConfirm(it.coerceIn(valueRange)) } },
                enabled = valid
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/**
 * 单行单选标签组（横向可滚动）：全圆 pill，选中 = 琥珀金软底 + 金字 + 金描边。
 * 自定义绘制以贴合设计稿，不走 M3 FilterChip 默认配色。
 * 选中态颜色平滑过渡 + 按压弹性缩放。
 */
@Composable
fun <T> ChipSelector(
    options: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        options.forEach { (value, label) ->
            val isOn = value == selected
            val bg by androidx.compose.animation.animateColorAsState(
                if (isOn) cs.primary.copy(alpha = 0.14f) else cs.surface,
                androidx.compose.animation.core.tween(220), label = "chipBg"
            )
            val borderColor by androidx.compose.animation.animateColorAsState(
                if (isOn) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant,
                androidx.compose.animation.core.tween(220), label = "chipBorder"
            )
            val fg by androidx.compose.animation.animateColorAsState(
                if (isOn) cs.primary else cs.onSurfaceVariant,
                androidx.compose.animation.core.tween(220), label = "chipFg"
            )
            val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .pressScale(interactionSource)
                    .clip(RoundedCornerShape(99.dp))
                    .background(bg)
                    .border(
                        width = 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(99.dp)
                    )
                    .selectable(
                        selected = isOn,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelect(value) }
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Normal,
                    color = fg
                )
            }
        }
    }
}

/** 水印颜色选择：一排圆形色块 */
@Composable
fun ColorDotSelector(
    colors: List<Int>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.forEach { argb ->
            val color = Color(argb)
            val isSelected = argb == selected
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(color, CircleShape)
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0x33000000),
                        shape = CircleShape
                    )
                    .selectable(selected = isSelected, onClick = { onSelect(argb) })
            )
        }
    }
}

/** 数值格式化：整数显示整数，小数保留一位 */
private fun formatValue(value: Float): String {
    val rounded = value.roundToInt()
    return if (kotlin.math.abs(value - rounded) < 0.05f) {
        rounded.toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}
