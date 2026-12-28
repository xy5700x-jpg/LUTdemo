package com.example.lutdemo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.watermark.ExifWatermarkFormatter
import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import com.example.lutdemo.ui.theme.Ld
import java.util.Locale

/**
 * 「水印」面板：类型、内容、九宫格位置、字号 / 不透明度 / 边距。
 *
 * EXIF 模式下会实时显示模板渲染结果，字段缺失时提示「不会绘制」，避免用户以为坏了。
 */
@Composable
fun WatermarkPanel(
    config: WatermarkConfig,
    exif: ExifInfo?,
    onUpdate: (WatermarkConfig) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        SectionLabel("水印类型")
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OptionButton(
                text = "关闭",
                selected = config.mode == WatermarkMode.NONE,
                modifier = Modifier.weight(1f)
            ) { onUpdate(config.copy(mode = WatermarkMode.NONE)) }
            OptionButton(
                text = "自定义文字",
                selected = config.mode == WatermarkMode.CUSTOM,
                modifier = Modifier.weight(1f)
            ) { onUpdate(config.copy(mode = WatermarkMode.CUSTOM)) }
            OptionButton(
                text = "EXIF 参数",
                selected = config.mode == WatermarkMode.EXIF,
                modifier = Modifier.weight(1f)
            ) { onUpdate(config.copy(mode = WatermarkMode.EXIF)) }
        }

        Spacer(Modifier.height(13.dp))

        when (config.mode) {
            WatermarkMode.CUSTOM -> {
                LdTextField(
                    value = config.text,
                    onValueChange = { onUpdate(config.copy(text = it)) },
                    placeholder = "输入水印文字"
                )
                Spacer(Modifier.height(7.dp))
                HintText("例如：© 你的名字 · 2026")
            }

            WatermarkMode.EXIF -> {
                LdTextField(
                    value = config.template,
                    onValueChange = { onUpdate(config.copy(template = it)) },
                    placeholder = "{model} | {lens} | {aperture} {shutter} {iso}"
                )
                Spacer(Modifier.height(7.dp))
                HintText(
                    "占位符：" + ExifWatermarkFormatter.SUPPORTED_KEYS.joinToString(" ") +
                        "\n用 | 分段，某段字段全缺失时整段隐藏，不会留下空标签。"
                )
                val preview = remember(exif, config.template) {
                    runCatching { ExifWatermarkFormatter.format(exif, config.template) }
                        .getOrDefault("")
                }
                HintText(
                    text = if (preview.isEmpty()) "当前照片没有这些 EXIF，水印不会绘制" else "预览：$preview",
                    color = if (preview.isEmpty()) Ld.Dim2 else Ld.Accent
                )
            }

            WatermarkMode.NONE -> HintText("关闭后导出图不带任何文字。")
        }

        Spacer(Modifier.height(14.dp))
        SectionLabel("位置")
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.Top) {
            PositionGrid(selected = config.position, onSelect = { onUpdate(config.copy(position = it)) })
            Spacer(Modifier.width(18.dp))
            Column(Modifier.padding(top = 2.dp)) {
                HintText("点选九宫格里的一格，\n水印会贴到对应的角或边。")
                Spacer(Modifier.height(8.dp))
                HintText("字号与边距都按图片短边的百分比计算，所以预览和导出原图看起来一致。")
            }
        }

        Spacer(Modifier.height(12.dp))
        SliderRow(
            label = "字号（短边占比）",
            value = config.fontSizePercent,
            range = 1f..10f,
            valueText = String.format(Locale.US, "%.1f%%", config.fontSizePercent),
            onChange = { onUpdate(config.copy(fontSizePercent = it)) }
        )
        SliderRow(
            label = "不透明度",
            value = config.alpha * 100f,
            range = 0f..100f,
            valueText = String.format(Locale.US, "%.0f%%", config.alpha * 100f),
            onChange = { onUpdate(config.copy(alpha = it / 100f)) }
        )
        SliderRow(
            label = "边距（短边占比）",
            value = config.marginPercent,
            range = 0f..10f,
            valueText = String.format(Locale.US, "%.1f%%", config.marginPercent),
            onChange = { onUpdate(config.copy(marginPercent = it)) }
        )
    }
}
