package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.watermark.ExifWatermarkFormatter
import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import com.example.lutdemo.core.watermark.WatermarkPosition
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.ColorDotSelector
import com.example.lutdemo.ui.components.SectionCard
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 「水印」分页：模式（关闭 / 自定义文字 / EXIF 参数）、模板、颜色、透明度、字号、边距、位置。
 */
@Composable
fun WatermarkSection(
    config: WatermarkConfig,
    exif: ExifInfo?,
    viewModel: EditorViewModel,
    onPickLogo: () -> Unit = {}
) {
    SectionCard(title = "水印") {
        ChipSelector(
            options = listOf(
                WatermarkMode.NONE to "关闭",
                WatermarkMode.CUSTOM to "自定义文字",
                WatermarkMode.EXIF to "EXIF 参数"
            ),
            selected = config.mode,
            onSelect = { mode -> viewModel.updateWatermark { it.copy(mode = mode) } }
        )

        when (config.mode) {
            WatermarkMode.CUSTOM -> {
                OutlinedTextField(
                    value = config.text,
                    onValueChange = { text -> viewModel.updateWatermark { it.copy(text = text) } },
                    label = { Text("水印文字") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            WatermarkMode.EXIF -> {
                OutlinedTextField(
                    value = config.template,
                    onValueChange = { template ->
                        viewModel.updateWatermark { it.copy(template = template) }
                    },
                    label = { Text("模板（用 | 分段）") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "占位符：" + ExifWatermarkFormatter.SUPPORTED_KEYS.joinToString(" "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val preview = remember(exif, config.template) {
                    runCatching { ExifWatermarkFormatter.format(exif, config.template) }.getOrDefault("")
                }
                Text(
                    text = if (preview.isEmpty()) "当前 EXIF 缺失，水印不会绘制" else "预览：$preview",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            WatermarkMode.NONE -> Unit
        }

        if (config.mode != WatermarkMode.NONE) {
            ColorDotSelector(
                colors = listOf(
                    0xFFFFFFFF.toInt(),
                    0xFF000000.toInt(),
                    0xFFFFB300.toInt(),
                    0xFFFF5252.toInt(),
                    0xFF4FC3F7.toInt()
                ),
                selected = config.color,
                onSelect = { color -> viewModel.updateWatermark { it.copy(color = color) } }
            )
            AdjustSlider(
                label = "不透明度",
                value = config.alpha * 100f,
                valueRange = 0f..100f,
                valueText = "${(config.alpha * 100).roundToInt()}%",
                onChange = { value -> viewModel.updateWatermark { it.copy(alpha = value / 100f) } }
            )
            AdjustSlider(
                label = "字号（短边占比 %）",
                value = config.fontSizePercent,
                valueRange = 1f..10f,
                valueText = String.format(Locale.US, "%.1f%%", config.fontSizePercent),
                onChange = { value -> viewModel.updateWatermark { it.copy(fontSizePercent = value) } }
            )
            AdjustSlider(
                label = "边距（短边占比 %）",
                value = config.marginPercent,
                valueRange = 0f..10f,
                valueText = String.format(Locale.US, "%.1f%%", config.marginPercent),
                onChange = { value -> viewModel.updateWatermark { it.copy(marginPercent = value) } }
            )
            ChipSelector(
                options = listOf(
                    WatermarkPosition.TOP_LEFT to "左上",
                    WatermarkPosition.TOP_RIGHT to "右上",
                    WatermarkPosition.BOTTOM_LEFT to "左下",
                    WatermarkPosition.BOTTOM_RIGHT to "右下",
                    WatermarkPosition.CENTER to "居中"
                ),
                selected = config.position,
                onSelect = { position -> viewModel.updateWatermark { it.copy(position = position) } }
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "字号与边距都按图片短边百分比换算，预览与全尺寸导出视觉一致。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    SectionCard(title = "图片水印（logo）") {
        if (config.imagePath == null) {
            OutlinedButton(onClick = onPickLogo, modifier = Modifier.fillMaxWidth()) {
                Text("选择 logo 图片（PNG 透明底最佳）")
            }
        } else {
            Text(
                text = "当前 logo：${config.imagePath.substringAfterLast('/')}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AdjustSlider(
                label = "logo 宽度（短边占比 %）",
                value = config.imageScalePercent,
                valueRange = 2f..40f,
                valueText = String.format(Locale.US, "%.1f%%", config.imageScalePercent),
                onChange = { v -> viewModel.updateWatermark { it.copy(imageScalePercent = v) } }
            )
            AdjustSlider(
                label = "logo 不透明度",
                value = config.imageOpacity * 100f,
                valueRange = 0f..100f,
                valueText = "${(config.imageOpacity * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateWatermark { it.copy(imageOpacity = v / 100f) } }
            )
            AdjustSlider(
                label = "logo 边距（短边占比 %）",
                value = config.imageMarginPercent,
                valueRange = 0f..10f,
                valueText = String.format(Locale.US, "%.1f%%", config.imageMarginPercent),
                onChange = { v -> viewModel.updateWatermark { it.copy(imageMarginPercent = v) } }
            )
            ChipSelector(
                options = listOf(
                    WatermarkPosition.TOP_LEFT to "左上",
                    WatermarkPosition.TOP_RIGHT to "右上",
                    WatermarkPosition.BOTTOM_LEFT to "左下",
                    WatermarkPosition.BOTTOM_RIGHT to "右下",
                    WatermarkPosition.CENTER to "居中"
                ),
                selected = config.imagePosition,
                onSelect = { position -> viewModel.updateWatermark { it.copy(imagePosition = position) } }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPickLogo) { Text("更换 logo") }
                TextButton(onClick = viewModel::clearWatermarkLogo) { Text("移除 logo") }
            }
        }
        Text(
            text = "图片水印与上面文字水印互相独立：可只放 logo、只放文字，或两者同时出现。" +
                "logo 按短边百分比缩放，预览与全尺寸导出一致。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
