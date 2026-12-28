package com.example.lutdemo.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.watermark.ExifWatermarkFormatter
import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import com.example.lutdemo.core.watermark.WatermarkPosition
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.ColorDotSelector
import com.example.lutdemo.ui.components.CompareMode
import com.example.lutdemo.ui.components.CompareView
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.roundToInt

/**
 * Demo 主页面：
 * 选图 → 选 LUT → 调色 / 水印 → 对比预览 → 导出。
 */
@Composable
fun MainScreen(viewModel: EditorViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // 一次性消息 → Snackbar
    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    // 系统相册（Photo Picker，无需权限）
    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(viewModel::onImageSelected) }

    // 本地文件选择（SAF，用来选 .cube）
    val pickLut = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::onLutSelected) }

    var showExportDialog by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(CompareMode.SPLIT) }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "图像管线 Demo",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "EXIF · 3D LUT · 调色 · 水印 · 导出（不含相机通信）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("选择图片") }

                OutlinedButton(
                    onClick = { pickLut.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f)
                ) { Text("选择 LUT") }

                OutlinedButton(
                    onClick = { showExportDialog = true },
                    enabled = state.imageUri != null,
                    modifier = Modifier.weight(1f)
                ) { Text("导出") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = viewModel::onSampleLutSelected) { Text("示例 LUT") }
                TextButton(onClick = viewModel::savePreset) { Text("保存预设") }
                TextButton(onClick = viewModel::loadPreset) { Text("载入预设") }
                TextButton(onClick = viewModel::resetParams) { Text("重置") }
            }

            if (state.isLoading || state.isExporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            val original = state.original
            if (original == null) {
                EmptyHint()
            } else {
                val processed = state.processed ?: original
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipSelector(
                        options = listOf(
                            CompareMode.SPLIT to "分屏对比",
                            CompareMode.ORIGINAL to "原图",
                            CompareMode.PROCESSED to "效果"
                        ),
                        selected = compareMode,
                        onSelect = { compareMode = it }
                    )
                    CompareView(
                        original = original,
                        processed = processed,
                        mode = compareMode,
                        modifier = Modifier.height(340.dp)
                    )
                    ExifSummary(state.exif)
                }
            }

            LutSection(state, viewModel)
            AdjustSection(state.params.adjustments, viewModel)
            WatermarkSection(state.params.watermark, state.exif, viewModel)

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showExportDialog) {
        ExportDialog(
            onDismiss = { showExportDialog = false },
            onConfirm = { format, quality, keepExif ->
                showExportDialog = false
                viewModel.export(format, quality, keepExif)
            }
        )
    }
}

/** 没有选图时的占位提示 */
@Composable
private fun EmptyHint() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "点击「选择图片」开始（支持 JPG / PNG）",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 预览下方的一行 EXIF 摘要 */
@Composable
private fun ExifSummary(exif: ExifInfo?) {
    if (exif == null) return
    val parts = listOfNotNull(
        exif.model,
        exif.lens,
        exif.apertureText,
        exif.shutterText,
        exif.isoText,
        exif.focalText,
        exif.dateTimeText
    )
    if (parts.isEmpty()) return
    Text(
        text = parts.joinToString("  ·  "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** LUT 区块：加载状态、强度、移除按钮 */
@Composable
private fun LutSection(state: EditorUiState, viewModel: EditorViewModel) {
    SectionCard(title = "3D LUT") {
        Text(
            text = state.lutName ?: "未加载 LUT（可点上方「选择 LUT」或「示例 LUT」）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.params.lutPath != null) {
            AdjustSlider(
                label = "LUT 强度",
                value = state.params.lutStrength * 100f,
                valueRange = 0f..100f,
                valueText = "${(state.params.lutStrength * 100).roundToInt()}%",
                onChange = { viewModel.setLutStrength(it / 100f) }
            )
            TextButton(onClick = viewModel::clearLut) { Text("移除 LUT") }
        }
    }
}

/** 基础调色区块：六个滑块 */
@Composable
private fun AdjustSection(adjustments: Adjustments, viewModel: EditorViewModel) {
    SectionCard(title = "基础调色") {
        AdjustSlider(
            label = "亮度",
            value = adjustments.brightness,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(brightness = value) } }
        )
        AdjustSlider(
            label = "对比度",
            value = adjustments.contrast,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(contrast = value) } }
        )
        AdjustSlider(
            label = "饱和度",
            value = adjustments.saturation,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(saturation = value) } }
        )
        AdjustSlider(
            label = "色温",
            value = adjustments.temperature,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(temperature = value) } }
        )
        AdjustSlider(
            label = "色调",
            value = adjustments.tint,
            valueRange = -100f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(tint = value) } }
        )
        AdjustSlider(
            label = "暗角",
            value = adjustments.vignette,
            valueRange = 0f..100f,
            onChange = { value -> viewModel.updateAdjustments { it.copy(vignette = value) } }
        )
    }
}

/** 水印区块：模式、文字 / 模板、颜色、透明度、字号、边距、位置 */
@Composable
private fun WatermarkSection(
    config: WatermarkConfig,
    exif: ExifInfo?,
    viewModel: EditorViewModel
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
                val preview = ExifWatermarkFormatter.format(exif, config.template)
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
                valueText = String.format(java.util.Locale.US, "%.1f%%", config.fontSizePercent),
                onChange = { value -> viewModel.updateWatermark { it.copy(fontSizePercent = value) } }
            )
            AdjustSlider(
                label = "边距（短边占比 %）",
                value = config.marginPercent,
                valueRange = 0f..10f,
                valueText = String.format(java.util.Locale.US, "%.1f%%", config.marginPercent),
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
        }
    }
}

/** 导出对话框：格式、JPG 质量、是否保留 EXIF */
@Composable
private fun ExportDialog(
    onDismiss: () -> Unit,
    onConfirm: (ImageExporter.Format, Int, Boolean) -> Unit
) {
    var format by remember { mutableStateOf(ImageExporter.Format.JPEG) }
    var quality by remember { mutableFloatStateOf(92f) }
    var keepExif by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导出图片") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChipSelector(
                    options = listOf(
                        ImageExporter.Format.JPEG to "JPG",
                        ImageExporter.Format.PNG to "PNG"
                    ),
                    selected = format,
                    onSelect = { format = it }
                )
                if (format == ImageExporter.Format.JPEG) {
                    AdjustSlider(
                        label = "JPG 质量",
                        value = quality,
                        valueRange = 0f..100f,
                        valueText = quality.roundToInt().toString(),
                        onChange = { quality = it }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(
                        checked = keepExif,
                        onCheckedChange = { keepExif = it },
                        enabled = format == ImageExporter.Format.JPEG
                    )
                    Text(
                        text = "保留原始 EXIF",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Text(
                    text = "保存位置：相册 Pictures/LUTDemo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(format, quality.roundToInt(), keepExif) }) {
                Text("导出")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
