package com.example.lutdemo.ui.components

import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.core.watermark.WatermarkPosition
import com.example.lutdemo.ui.theme.Ld

/**
 * 「标签 + 数值」+ 细滑块的组合控件。
 *
 * 滑块轨道/拇指都是自绘的：Material3 默认拇指是竖条，和暗色照片界面的气质不搭。
 */
@Composable
fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = Ld.Sub,
                letterSpacing = 0.3.sp
            )
            Text(
                text = valueText,
                fontSize = 11.5.sp,
                color = Ld.Accent,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(4.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(26.dp),
            thumb = {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(20.dp).background(Color(0x2EE4B04E), CircleShape))
                    Box(Modifier.size(13.dp).background(Color.White, CircleShape))
                }
            },
            track = { sliderState ->
                val span = sliderState.valueRange.endInclusive - sliderState.valueRange.start
                val fraction = if (span > 0f) {
                    ((sliderState.value - sliderState.valueRange.start) / span).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x1FFFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .background(Ld.Accent)
                    )
                }
            }
        )
    }
}

/**
 * 顶部分段控件：3 个等宽标签 + 一个会滑动的高亮药丸。
 */
@Composable
fun SegmentedTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(38.dp)
    ) {
        val cellWidth = maxWidth / labels.size
        val offsetX by animateDpAsState(
            targetValue = cellWidth * selected,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
            label = "segment"
        )
        Box(
            modifier = Modifier
                .offset(x = offsetX)
                .width(cellWidth)
                .fillMaxHeight()
                .padding(3.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0x14FFFFFF))
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { index, label ->
                val isSelected = index == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        letterSpacing = 0.3.sp,
                        color = if (isSelected) Ld.Txt else Ld.Dim,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

/** 等宽选一个的胶囊按钮（水印类型等） */
@Composable
fun OptionButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val background by animateColorAsState(
        targetValue = if (selected) Ld.AccentSoft else Color(0x0BFFFFFF),
        animationSpec = tween(240),
        label = "optionBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Ld.AccentLine else Color.Transparent,
        animationSpec = tween(240),
        label = "optionBorder"
    )
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(11.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            color = if (selected) Ld.Accent else Color(0xFFA9A9B3),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

/** 水印位置的九宫格选择器 */
@Composable
fun PositionGrid(
    selected: WatermarkPosition,
    onSelect: (WatermarkPosition) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf(
            WatermarkPosition.TOP_LEFT,
            WatermarkPosition.TOP_CENTER,
            WatermarkPosition.TOP_RIGHT
        ),
        listOf(
            WatermarkPosition.CENTER_LEFT,
            WatermarkPosition.CENTER,
            WatermarkPosition.CENTER_RIGHT
        ),
        listOf(
            WatermarkPosition.BOTTOM_LEFT,
            WatermarkPosition.BOTTOM_CENTER,
            WatermarkPosition.BOTTOM_RIGHT
        )
    )
    Column(
        modifier = modifier.width(96.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                row.forEach { position ->
                    val isOn = position == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isOn) Ld.AccentSoft else Color(0x08FFFFFF))
                            .border(
                                width = 1.dp,
                                color = if (isOn) Ld.Accent.copy(alpha = 0.55f) else Color(0x16FFFFFF),
                                shape = RoundedCornerShape(7.dp)
                            )
                            .clickable { onSelect(position) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(if (isOn) Ld.Accent else Color(0x38FFFFFF), CircleShape)
                        )
                    }
                }
            }
        }
    }
}

/** 暗色输入框 */
@Composable
fun LdTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = TextStyle(color = Ld.Txt, fontSize = 12.5.sp),
        cursorBrush = SolidColor(Ld.Accent),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(Ld.Shade)
                    .border(1.dp, Ld.Line, RoundedCornerShape(11.dp))
                    .padding(horizontal = 13.dp, vertical = 11.dp)
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 12.5.sp,
                        color = Ld.Dim2
                    )
                }
                inner()
            }
        }
    )
}

/** 小节标题（全大写细间距） */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = 10.5.sp,
        letterSpacing = 1.1.sp,
        fontWeight = FontWeight.SemiBold,
        color = Ld.Dim2
    )
}

/** 说明文字 */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier, color: Color = Ld.Dim2) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = 10.5.sp,
        lineHeight = 16.sp,
        color = color
    )
}

/** 一行「左标题 / 右数值」 */
@Composable
fun InfoLine(label: String, value: String, modifier: Modifier = Modifier, showDivider: Boolean = true) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 11.5.sp, color = Ld.Dim)
        Text(text = value, fontSize = 11.5.sp, color = Color(0xFFD6D6DC), fontWeight = FontWeight.Medium)
    }
    if (showDivider) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x0BFFFFFF))
        )
    }
}

/** 主行动按钮（金色渐变 + 高光扫过） */
@Composable
fun GoldButton(
    text: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
    icon: LdIconKind? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFFF0C878), Ld.Accent, Ld.AccentDeep)
                )
            )
            .clickable(enabled = enabled && !loading) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                LdIcon(icon, size = 15.dp, color = Color(0xFF151006), stroke = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = Color(0xFF151006)
            )
        }
    }
}

/** 细分割线 */
@Composable
fun LdDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0x0DFFFFFF))
    )
}

/** 居中的小标签（角标） */
@Composable
fun SmallBadge(text: String) {
    Text(
        text = text,
        fontSize = 10.5.sp,
        letterSpacing = 0.6.sp,
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(Color(0x8C000000))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}
