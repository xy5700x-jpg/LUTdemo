package com.example.lutdemo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.theme.Ld
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 导出抽屉：格式、JPG 质量、输出尺寸 / 体积估算。
 *
 * 明确写出「原图分辨率」，因为这个 App 的核心承诺之一就是导出不缩水。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    state: EditorUiState,
    onDismiss: () -> Unit,
    onExport: (ImageExporter.Format, Int, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var format by remember { mutableStateOf(ImageExporter.Format.JPEG) }
    var quality by remember { mutableFloatStateOf(100f) }
    var keepExif by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF191920),
        contentColor = Ld.Txt,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 12.dp, bottom = 16.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .background(Color(0x2EFFFFFF), RoundedCornerShape(99.dp))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp)
        ) {
            Text(
                text = "导出照片",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ld.Txt
            )
            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionButton(
                    text = "JPG",
                    selected = format == ImageExporter.Format.JPEG,
                    modifier = Modifier.weight(1f)
                ) { format = ImageExporter.Format.JPEG }
                OptionButton(
                    text = "PNG",
                    selected = format == ImageExporter.Format.PNG,
                    modifier = Modifier.weight(1f)
                ) { format = ImageExporter.Format.PNG }
            }

            if (format == ImageExporter.Format.JPEG) {
                SliderRow(
                    label = "画质",
                    value = quality,
                    range = 60f..100f,
                    valueText = quality.roundToInt().toString(),
                    onChange = { quality = it }
                )
            } else {
                Spacer(Modifier.height(10.dp))
                HintText("PNG 为无损格式，不需要设置画质（体积会明显变大）。")
            }

            Spacer(Modifier.height(6.dp))
            InfoLine(
                label = "输出尺寸",
                value = if (state.imageWidth > 0) {
                    "${state.imageWidth} × ${state.imageHeight}（原图）"
                } else {
                    "原图分辨率"
                }
            )
            InfoLine(label = "预计体积", value = estimateSize(state, format, quality))
            InfoLine(label = "保存位置", value = "相册 / LUTDemo", showDivider = false)

            if (format == ImageExporter.Format.JPEG) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "保留原始 EXIF", fontSize = 11.5.sp, color = Ld.Sub)
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = keepExif,
                        onCheckedChange = { keepExif = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF151006),
                            checkedTrackColor = Ld.Accent,
                            uncheckedThumbColor = Ld.Dim,
                            uncheckedTrackColor = Color(0x1FFFFFFF),
                            uncheckedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.scale(0.82f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            GoldButton(
                text = if (state.isExporting) "正在导出…" else "导出",
                loading = state.isExporting,
                enabled = state.hasImage,
                icon = LdIconKind.EXPORT,
                onClick = { onExport(format, quality.roundToInt(), keepExif) }
            )
        }
    }
}

/** 粗略体积估算，只用于给用户一个数量级参考 */
private fun estimateSize(
    state: EditorUiState,
    format: ImageExporter.Format,
    quality: Float
): String {
    val pixels = state.imageWidth.toLong() * state.imageHeight
    if (pixels <= 0L) return "—"
    val bytes = if (format == ImageExporter.Format.PNG) {
        pixels * 3
    } else {
        // JPEG 经验系数：q100 约 0.18 B/px，q60 约 0.07 B/px
        (pixels * (0.05 + quality / 100.0 * 0.13)).toLong()
    }
    val mb = bytes / 1048576.0
    return if (mb >= 1.0) String.format(Locale.US, "≈ %.1f MB", mb)
    else String.format(Locale.US, "≈ %.0f KB", mb * 1024)
}
