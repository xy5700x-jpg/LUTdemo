package com.example.lutdemo.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.CompareMode
import com.example.lutdemo.ui.components.CompareView
import com.example.lutdemo.ui.sections.ColorSection
import com.example.lutdemo.ui.sections.CurveSection
import com.example.lutdemo.ui.sections.DetailSection
import com.example.lutdemo.ui.sections.EffectsSection
import com.example.lutdemo.ui.sections.FilmSection
import com.example.lutdemo.ui.sections.FrameSection
import com.example.lutdemo.ui.sections.GeometrySection
import com.example.lutdemo.ui.sections.GradingSection
import com.example.lutdemo.ui.sections.HealSection
import com.example.lutdemo.ui.sections.HslSection
import com.example.lutdemo.ui.sections.LightSection
import com.example.lutdemo.ui.sections.LocalSection
import com.example.lutdemo.ui.sections.LutSection
import com.example.lutdemo.ui.sections.PresetsSection
import com.example.lutdemo.ui.sections.WatermarkSection
import kotlin.math.roundToInt

/** 批量导出时暂存的导出选项 */
private data class BatchOptions(
    val format: ImageExporter.Format = ImageExporter.Format.JPEG,
    val quality: Int = 95,
    val keepExif: Boolean = true
)

/**
 * 主页面：
 * 选图 → 配方 / LUT / 光效 / 曲线 / 颜色 / 混色 / 分级 / 效果 / 水印 → 对比预览 → 导出。
 *
 * 布局参考 Lightroom 移动端：上方预览 + 对比交互，下方一排工具分页，每页只显示当前工具的面板。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    // RAW 文件：系统相册通常不显示 RAW，走 SAF 文件选择器（*/* 兼容各家文件管理器对 RAW MIME 的差异）
    val context = LocalContext.current
    val pickRaw = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { picked ->
            // 尽量拿到持久读权限，这样退出重开后草稿恢复还能重新读取同一个 RAW
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    picked,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onRawSelected(picked)
        }
    }

    // 本地文件选择（SAF，用来选 .cube）
    val pickLut = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::onLutSelected) }

    // 预设文件导入 / 导出
    val pickPresetImport = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importPreset) }
    val createPresetDoc = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportPreset) }

    // 参考图追色：选一张参考图 → 分析统计 → 自动套参数
    val pickReference = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(viewModel::matchReference) }

    // 分享包 zip 导入 / 导出
    val pickBundleImport = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importBundle) }
    val createBundleDoc = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let(viewModel::exportBundle) }

    // 批量导出：多选图片 → 依次套用当前参数（或快照参数）导出
    var batchOptions by remember { mutableStateOf(BatchOptions()) }
    var batchOverride by remember { mutableStateOf<EditParams?>(null) }
    val batchContract = remember { ActivityResultContracts.PickMultipleVisualMedia() }
    val pickBatch = rememberLauncherForActivityResult(contract = batchContract) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.exportBatch(
                uris,
                batchOptions.format,
                batchOptions.quality,
                batchOptions.keepExif,
                batchOverride
            )
        }
        batchOverride = null
    }

    var showExportDialog by remember { mutableStateOf(false) }
    var showBatchDialog by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(CompareMode.SPLIT) }
    var tool by remember { mutableStateOf(EditorTool.PRESETS) }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            // 标题 + 撤销 / 重做 / 重置
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LUTdemo",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "LUT · 曲线 · 局部 · 细节 · 胶片 · 裁剪 · 修复 · 画框 · RAW",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = viewModel::undo, enabled = state.canUndo) { Text("撤销") }
                TextButton(onClick = viewModel::redo, enabled = state.canRedo) { Text("重做") }
                TextButton(onClick = viewModel::resetParams) { Text("重置") }
            }

            // 操作按钮：按钮较多，用 FlowRow 自动换行（窄屏 / 大字体不会挤出屏幕）
            val actionPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    contentPadding = actionPadding
                ) { Text("选择图片") }

                OutlinedButton(
                    onClick = { pickRaw.launch(arrayOf("*/*")) },
                    contentPadding = actionPadding
                ) { Text("导入 RAW") }

                OutlinedButton(
                    onClick = { pickLut.launch(arrayOf("*/*")) },
                    contentPadding = actionPadding
                ) { Text("导入 LUT") }

                OutlinedButton(
                    onClick = viewModel::onAiRetouch,
                    enabled = !state.aiLoading,
                    contentPadding = actionPadding
                ) { Text(if (state.aiLoading) "AI…" else "AI 修图") }

                OutlinedButton(
                    onClick = { showExportDialog = true },
                    enabled = state.imageUri != null,
                    contentPadding = actionPadding
                ) { Text("导出") }

                OutlinedButton(
                    onClick = { showBatchDialog = true },
                    enabled = !state.batchRunning,
                    contentPadding = actionPadding
                ) { Text("批量导出") }

                OutlinedButton(
                    onClick = viewModel::toggleHistogram,
                    contentPadding = actionPadding
                ) { Text(if (state.showHistogram) "直方图 开" else "直方图 关") }
            }

            if (state.isLoading || state.isExporting || state.aiLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (state.batchRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "批量导出中 ${state.batchDone}/${state.batchTotal}" +
                            if (state.batchFailed > 0) "（失败 ${state.batchFailed}）" else "",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::cancelBatch) { Text("取消") }
                }
            }

            val original = state.original
            if (original == null) {
                EmptyHint()
            } else {
                val processed = state.processed ?: original
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChipSelector(
                            options = listOf(
                                CompareMode.SPLIT to "分屏对比",
                                CompareMode.ORIGINAL to "原图",
                                CompareMode.PROCESSED to "效果"
                            ),
                            selected = compareMode,
                            onSelect = { compareMode = it },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = state.eyedropperActive,
                            onClick = viewModel::toggleEyedropper,
                            label = { Text("吸管") }
                        )
                    }
                    val tapHint: String? = when {
                        state.eyedropperActive -> "吸管已开启：点画面中性灰区域"
                        state.healMode -> "修复模式：点画面上的污点"
                        state.maskTapActive -> "局部蒙版：点画面取点"
                        else -> null
                    }
                    val onCanvasTap: ((Float, Float) -> Unit)? = when {
                        state.eyedropperActive -> viewModel::onPickColor
                        state.healMode -> viewModel::onHealTap
                        state.maskTapActive -> viewModel::onMaskTap
                        else -> null
                    }
                    CompareView(
                        original = original,
                        processed = processed,
                        mode = compareMode,
                        modifier = Modifier.height(320.dp),
                        showHistogram = state.showHistogram,
                        histogram = state.histogram,
                        tapHint = tapHint,
                        onTap = onCanvasTap
                    )
                    state.rawInfo?.let { info ->
                        Text(
                            text = info.summary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    ExifSummary(state.exif)
                    state.aiSummary?.let { summary ->
                        Text(
                            text = "AI：$summary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "长按预览看原图；分屏模式拖动分割线；「吸管」校准白平衡；「修复 / 局部」可点画面取点",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 工具分页：每页只显示一个面板，避免页面过长
            ChipSelector(
                options = EditorTool.entries.map { it to it.label },
                selected = tool,
                onSelect = { tool = it }
            )

            when (tool) {
                EditorTool.PRESETS -> PresetsSection(
                    state = state,
                    viewModel = viewModel,
                    onImportPreset = { pickPresetImport.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onExportPreset = { createPresetDoc.launch("lutdemo-preset.json") },
                    onPickReference = {
                        pickReference.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onExportBundle = { createBundleDoc.launch("lutdemo-bundle.zip") },
                    onImportBundle = { pickBundleImport.launch(arrayOf("application/zip", "*/*")) },
                    onBatchSnapshot = { snapshot ->
                        batchOverride = snapshot.params
                        batchOptions = BatchOptions()
                        pickBatch.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )

                EditorTool.LIGHT -> LightSection(state, viewModel)
                EditorTool.CURVE -> CurveSection(state, viewModel)
                EditorTool.COLOR -> ColorSection(state, viewModel)
                EditorTool.HSL -> HslSection(state, viewModel)
                EditorTool.GRADING -> GradingSection(state, viewModel)
                EditorTool.LOCAL -> LocalSection(state, viewModel)
                EditorTool.DETAIL -> DetailSection(state, viewModel)
                EditorTool.EFFECTS -> EffectsSection(state, viewModel)
                EditorTool.FILM -> FilmSection(state, viewModel)
                EditorTool.FRAME -> FrameSection(state, viewModel)
                EditorTool.GEOMETRY -> GeometrySection(state, viewModel)
                EditorTool.HEAL -> HealSection(state, viewModel)
                EditorTool.LUT -> LutSection(
                    state = state,
                    onImportLut = { pickLut.launch(arrayOf("*/*")) },
                    viewModel = viewModel
                )

                EditorTool.WATERMARK -> WatermarkSection(
                    config = state.params.watermark,
                    exif = state.exif,
                    viewModel = viewModel
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showExportDialog) {
        ExportDialog(
            title = "导出图片",
            confirmLabel = "导出",
            note = "未做任何编辑且格式一致时，直接无损复制原文件（不重新压缩）；" +
                "有编辑时按原图分辨率渲染，仅内存不足时兜底降采样。" +
                "JPG 为有损格式，要完全无损请选 PNG。",
            onDismiss = { showExportDialog = false },
            onConfirm = { format, quality, keepExif ->
                showExportDialog = false
                viewModel.export(format, quality, keepExif)
            }
        )
    }

    if (showBatchDialog) {
        ExportDialog(
            title = "批量导出",
            confirmLabel = "选择图片",
            note = "下一步会打开系统相册多选图片；选中的每张图都会套用当前的调色 / LUT / 水印 / 几何参数，" +
                "并各自保留自己的 EXIF。处理过程中可在页面顶部取消。",
            onDismiss = { showBatchDialog = false },
            onConfirm = { format, quality, keepExif ->
                showBatchDialog = false
                batchOptions = BatchOptions(format, quality, keepExif)
                pickBatch.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        )
    }

    // 上次未完成的草稿：启动时询问是否恢复
    if (state.draftAvailable) {
        AlertDialog(
            onDismissRequest = viewModel::discardDraft,
            title = { Text("恢复上次的编辑？") },
            text = {
                Text(
                    text = "检测到上次退出前未完成的调色参数，可以继续编辑上次那张图（如果图片已被系统清理，将无法恢复）。",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::restoreDraft) { Text("恢复") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::discardDraft) { Text("放弃") }
            }
        )
    }

    // 上次崩溃日志：方便远程定位闪退
    state.crashLog?.let { log ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = viewModel::consumeCrashLog,
            title = { Text("上次崩溃日志") },
            text = {
                SelectionContainer {
                    Text(
                        text = log,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .height(320.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(log))
                    viewModel.consumeCrashLog()
                }) { Text("复制并关闭") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::consumeCrashLog) { Text("关闭") }
            }
        )
    }

    // Gemini Key 输入
    if (state.showAiKeyDialog) {
        var key by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = viewModel::dismissAiKeyDialog,
            title = { Text("填入 Gemini 免费 API Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "到 aistudio.google.com 免费申请一个 Key，填一次即长期保存在本机，仅用于调用 Gemini 分析照片。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "免费额度每天上千次，每月修 20 张远远用不完。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.submitAiKey(key) }) { Text("保存并修图") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAiKeyDialog) { Text("取消") }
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
                text = "点击「选择图片」或「导入 RAW」开始（支持 JPG / PNG / WebP / RAW）",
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

/** 导出 / 批量导出共用的选项对话框：格式、JPG 质量、是否保留 EXIF */
@Composable
private fun ExportDialog(
    title: String,
    confirmLabel: String,
    note: String,
    onDismiss: () -> Unit,
    onConfirm: (ImageExporter.Format, Int, Boolean) -> Unit
) {
    var format by remember { mutableStateOf(ImageExporter.Format.JPEG) }
    var quality by remember { mutableFloatStateOf(100f) }
    var keepExif by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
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
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "保存位置：相册 Pictures/LUTDemo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(format, quality.roundToInt(), keepExif) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
