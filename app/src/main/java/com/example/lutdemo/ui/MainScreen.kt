package com.example.lutdemo.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lutdemo.R
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.export.CompareExporter
import com.example.lutdemo.core.export.ExportSettings
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.raw.RawInfo
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.CompareMode
import com.example.lutdemo.ui.components.CompareView
import com.example.lutdemo.ui.components.ScopeView
import com.example.lutdemo.ui.components.SectionCard
import com.example.lutdemo.core.ai.AiBatchOptions
import com.example.lutdemo.core.ai.AiBatchPlanner
import com.example.lutdemo.core.ai.AiConfig
import com.example.lutdemo.core.ai.AiPrompt
import com.example.lutdemo.core.ai.AiProvider
import com.example.lutdemo.core.ai.AiTask
import com.example.lutdemo.core.adjust.ScopeMode
import com.example.lutdemo.ui.sections.AiSection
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

/**
 * 主页面：
 * 选图 → 配方 / LUT / 光效 / 曲线 / 颜色 / 混色 / 分级 / 局部 / 细节 / 效果 / 胶片 / 画框 / 裁剪 / 修复 / 水印 → 对比预览 → 导出。
 *
 * 布局参考 Lightroom 移动端：上方预览 + 对比交互，下方一排工具分页，每页只显示当前工具的面板。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(viewModel: EditorViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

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

    // AI 批量修图：每张图独立分析 → 独立参数 → 独立导出
    var aiBatchSettings by remember { mutableStateOf(ExportSettings()) }
    var aiBatchOptions by remember { mutableStateOf(state.aiBatchOptions) }
    var aiBatchRawMode by remember { mutableStateOf(false) }
    var showAiBatchDialog by remember { mutableStateOf(false) }
    var showAiBatchExportDialog by remember { mutableStateOf(false) }
    var showWorkflowDialog by remember { mutableStateOf(false) }
    // 工程文件与规则文件的导入 / 导出
    val createProjectDoc = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportProject) }
    val pickProjectImport = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importProject) }
    val createRulesDoc = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportRules) }
    val pickRulesImport = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importRules) }
    val pickAiBatch = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.exportBatchAi(uris, aiBatchSettings, aiBatchOptions)
    }
    val pickAiBatchRaw = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.exportBatchAi(uris, aiBatchSettings, aiBatchOptions)
    }

    // 批量 RAW：SAF 多选（系统相册多选里常常看不到 ARW / CR3 等 RAW）
    var batchSettings by remember { mutableStateOf(ExportSettings()) }
    var batchOverride by remember { mutableStateOf<EditParams?>(null) }
    val pickBatchRaw = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.exportBatch(uris, batchSettings, batchOverride)
        }
        batchOverride = null
    }

    // 本地文件选择（SAF，用来选 .cube）
    val pickLut = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::onLutSelected) }

    // 导出当前调色为 .cube
    val createCubeDoc = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let(viewModel::exportCube) }

    // 预设文件导入 / 导出
    val pickPresetImport = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importPreset) }
    val createPresetDoc = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportPreset) }

    // Lightroom XMP 预设导入
    val pickXmp = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importXmp) }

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

    // 水印 logo / 叠加图层
    val pickLogo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(viewModel::importWatermarkLogo) }
    val pickOverlay = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(viewModel::importOverlay) }

    // 批量导出：多选图片 → 依次套用当前参数（或快照参数）导出
    val batchContract = remember { ActivityResultContracts.PickMultipleVisualMedia() }
    val pickBatch = rememberLauncherForActivityResult(contract = batchContract) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.exportBatch(uris, batchSettings, batchOverride)
        }
        batchOverride = null
    }

    var showExportDialog by remember { mutableStateOf(false) }
    var showBatchDialog by remember { mutableStateOf(false) }
    var showExifDialog by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var showCompareDialog by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(CompareMode.SPLIT) }
    val tool = state.activeTool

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

            // 标题栏：标题 / 副标题各占一行（单行省略，大字体也不会折词）；
            // 主题切换在标题右侧；撤销 / 重做 / 重置仅在加载图片后出现，避免空态拥挤
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LUTdemo",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "PRO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp
                )
                TextButton(
                    onClick = viewModel::cycleThemeMode,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Text(
                        when (state.themeMode) {
                            com.example.lutdemo.ui.theme.ThemeMode.SYSTEM -> "随系统"
                            com.example.lutdemo.ui.theme.ThemeMode.LIGHT -> "浅色"
                            com.example.lutdemo.ui.theme.ThemeMode.DARK -> "深色"
                        }
                    )
                }
            }
            Text(
                text = "LUT · 曲线 · 局部 · 细节 · 胶片 · 裁剪 · 修复 · 画框 · RAW",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.imageUri != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val titleBtnPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    TextButton(onClick = viewModel::undo, enabled = state.canUndo, contentPadding = titleBtnPadding) { Text("撤销") }
                    TextButton(onClick = viewModel::redo, enabled = state.canRedo, contentPadding = titleBtnPadding) { Text("重做") }
                    TextButton(onClick = viewModel::resetParams, contentPadding = titleBtnPadding) { Text("重置") }
                }
            }

            // 操作按钮：仅在加载图片后出现；空态由首页导入大卡承担入口
            if (state.imageUri != null) {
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

                    // 编辑 / 导出 / 批量类操作只在加载图片后出现，空态保持干净
                    if (state.imageUri != null) {
                        OutlinedButton(
                            onClick = viewModel::openAiPanel,
                            enabled = !state.aiLoading,
                            contentPadding = actionPadding
                        ) { Text(if (state.aiLoading) "AI…" else "AI 修图") }

                        OutlinedButton(
                            onClick = { showExportDialog = true },
                            enabled = !state.isExporting,
                            contentPadding = actionPadding
                        ) { Text("导出") }

                        OutlinedButton(
                            onClick = { showBatchDialog = true },
                            enabled = !state.batchRunning,
                            contentPadding = actionPadding
                        ) { Text("批量导出") }

                        OutlinedButton(
                            onClick = { showAiBatchDialog = true },
                            enabled = !state.aiBatchRunning,
                            contentPadding = actionPadding
                        ) { Text(if (state.aiBatchRunning) "AI 批量…" else "AI 批量") }

                        OutlinedButton(
                            onClick = { showWorkflowDialog = true },
                            contentPadding = actionPadding
                        ) { Text("工作流") }

                        OutlinedButton(
                            onClick = {
                                batchOverride = null
                                pickBatchRaw.launch(arrayOf("*/*"))
                            },
                            enabled = !state.batchRunning,
                            contentPadding = actionPadding
                        ) { Text("批量 RAW") }

                        OutlinedButton(
                            onClick = { showCompareDialog = true },
                            enabled = state.processed != null && !state.isExporting,
                            contentPadding = actionPadding
                        ) { Text("对比拼图") }

                        OutlinedButton(
                            onClick = viewModel::toggleHistogram,
                            contentPadding = actionPadding
                        ) { Text(if (state.showHistogram) "直方图 开" else "直方图 关") }
                    }
                }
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
            if (state.aiBatchRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI 批量 ${state.aiBatchDone}/${state.aiBatchTotal} · ${state.aiBatchCurrent}" +
                            " · ${state.aiBatchModel} · 导出 ${state.aiBatchExported}" +
                            " · 离线 ${state.aiBatchOffline}" +
                            if (state.aiBatchFailed > 0) " · 失败 ${state.aiBatchFailed}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::cancelBatch) { Text("取消") }
                }
            }

            val original = state.original
            if (original == null) {
                HomeEmpty(
                    onPickImage = {
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickRaw = { pickRaw.launch(arrayOf("*/*")) },
                    onPickLut = { pickLut.launch(arrayOf("*/*")) }
                )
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
                        state.maskTapActive -> if (state.maskEraseMode) "蒙版擦除：点画面擦除区域" else "局部蒙版：点画面取点"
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
                        modifier = Modifier.height(dimensionResource(R.dimen.preview_height)),
                        showHistogram = state.showHistogram,
                        histogram = state.histogram,
                        tapHint = tapHint,
                        onTap = onCanvasTap
                    )
                    if (state.scopeMode != ScopeMode.OFF) {
                        ScopeView(bitmap = processed, mode = state.scopeMode)
                    }
                    state.rawInfo?.let { info ->
                        Text(
                            text = info.summary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    ExifSummary(state.exif, onClick = { showExifDialog = true })
                    val editSummary = com.example.lutdemo.core.params.EditSummary.of(state.params)
                    Text(
                        text = if (editSummary.isEmpty) "调整概览 · 尚未改动（原图）"
                        else "调整概览 · 已改 ${editSummary.changedCount} 项（点击查看）",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (editSummary.isEmpty) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { showSummaryDialog = true }
                            .semantics { contentDescription = "查看当前调整概览" }
                    )
                    state.aiSummary?.let { summary ->
                        Text(
                            text = "AI：$summary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "长按预览看原图；分屏模式拖动分割线；「吸管」校准白平衡；「修复 / 局部」可点画面取点；点 EXIF 行看完整参数",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 工具分页与编辑面板只在加载图片后展开；空态用快速上手卡片，避免页面过长
            if (original != null) {
                // 工具分页：每页只显示一个面板，避免页面过长
                ChipSelector(
                    options = EditorTool.entries.map { it to it.label },
                    selected = tool,
                    onSelect = viewModel::setTool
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
                            batchSettings = ExportSettings()
                            pickBatch.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onImportXmp = { pickXmp.launch(arrayOf("*/*")) }
                    )

                    EditorTool.LIGHT -> LightSection(state, viewModel)
                    EditorTool.CURVE -> CurveSection(state, viewModel)
                    EditorTool.COLOR -> ColorSection(state, viewModel)
                    EditorTool.HSL -> HslSection(state, viewModel)
                    EditorTool.GRADING -> GradingSection(state, viewModel)
                    EditorTool.LOCAL -> LocalSection(state, viewModel)
                    EditorTool.DETAIL -> DetailSection(state, viewModel)
                    EditorTool.EFFECTS -> EffectsSection(state, viewModel, onPickOverlay = {
                        pickOverlay.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    })
                    EditorTool.FILM -> FilmSection(state, viewModel)
                    EditorTool.FRAME -> FrameSection(state, viewModel)
                    EditorTool.GEOMETRY -> GeometrySection(state, viewModel)
                    EditorTool.HEAL -> HealSection(state, viewModel)
                    EditorTool.LUT -> LutSection(
                        state = state,
                        onImportLut = { pickLut.launch(arrayOf("*/*")) },
                        viewModel = viewModel,
                        onExportCube = { createCubeDoc.launch("lutdemo_lut.cube") }
                    )

                    EditorTool.WATERMARK -> WatermarkSection(
                        config = state.params.watermark,
                        exif = state.exif,
                        viewModel = viewModel,
                        onPickLogo = {
                            pickLogo.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )

                    EditorTool.AI -> AiSection(state, viewModel)
                }
            } else {
                QuickStartCard()
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showExportDialog) {
        ExportDialog(
            title = "导出图片",
            confirmLabel = "导出",
            note = "未做任何编辑且格式一致、未改尺寸时，直接无损复制原文件（不重新压缩）；" +
                "有编辑时按原图分辨率渲染（或按所选长边缩小），仅内存不足时兜底降采样。" +
                "JPG 优先用 4:4:4 色度编码；要完全无损请选 PNG 或 16bit TIFF。",
            initial = ExportSettings(),
            onDismiss = { showExportDialog = false },
            onConfirm = { settings ->
                showExportDialog = false
                viewModel.export(settings)
            }
        )
    }

    if (showBatchDialog) {
        ExportDialog(
            title = "批量导出",
            confirmLabel = "选择图片",
            note = "下一步会打开系统相册多选图片；选中的每张图都会套用当前的调色 / LUT / 水印 / 几何参数，" +
                "并各自保留自己的 EXIF。处理过程中可在页面顶部取消。要批量处理 RAW 请用主界面的「批量 RAW」。",
            initial = batchSettings,
            onDismiss = { showBatchDialog = false },
            onConfirm = { settings ->
                showBatchDialog = false
                batchSettings = settings
                pickBatch.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        )
    }

    if (showWorkflowDialog) {
        WorkflowDialog(
            state = state,
            viewModel = viewModel,
            onExportProject = { createProjectDoc.launch("lutdemo-project.json") },
            onImportProject = { pickProjectImport.launch(arrayOf("application/json", "*/*")) },
            onExportRules = { createRulesDoc.launch("lutdemo-rules.json") },
            onImportRules = { pickRulesImport.launch(arrayOf("application/json", "*/*")) },
            onDismiss = { showWorkflowDialog = false }
        )
    }

    if (showAiBatchDialog) {
        AiBatchDialog(
            initial = state.aiBatchOptions,
            config = state.aiConfig,
            onDismiss = { showAiBatchDialog = false },
            onConfirm = { options, rawMode ->
                aiBatchOptions = options
                aiBatchRawMode = rawMode
                showAiBatchDialog = false
                showAiBatchExportDialog = true
            }
        )
    }

    if (showAiBatchExportDialog) {
        ExportDialog(
            title = "AI 批量 · 导出设置",
            confirmLabel = if (aiBatchRawMode) "选择 RAW 文件" else "选择图片",
            note = "每张图会先单独跑一次 AI 分析，再按它自己的方案全尺寸出图（不是共用一套参数）。" +
                "云端只上传 1024px 压缩预览，原图与 RAW 数据不上传；没配服务或断网时自动用离线顾问。" +
                "命名模板里的 {seq} 会按导出顺序编号，多套候选会自动加方案名后缀。",
            initial = aiBatchSettings,
            onDismiss = { showAiBatchExportDialog = false },
            onConfirm = { settings ->
                showAiBatchExportDialog = false
                aiBatchSettings = settings
                if (aiBatchRawMode) {
                    pickAiBatchRaw.launch(arrayOf("*/*"))
                } else {
                    pickAiBatch.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            }
        )
    }

    if (showCompareDialog) {
        var layout by remember { mutableStateOf(CompareExporter.Layout.HORIZONTAL) }
        AlertDialog(
            onDismissRequest = { showCompareDialog = false },
            title = { Text("导出前后对比拼图") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChipSelector(
                        options = CompareExporter.Layout.entries.map { it to it.label },
                        selected = layout,
                        onSelect = { layout = it }
                    )
                    Text(
                        text = "把当前原图与效果图拼成一张图保存到相册，带「原图 / 效果」角标，适合发社交平台做 Before / After。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showCompareDialog = false
                    viewModel.exportCompare(layout)
                }) { Text("导出拼图") }
            },
            dismissButton = {
                TextButton(onClick = { showCompareDialog = false }) { Text("取消") }
            }
        )
    }

    if (showExifDialog) {
        ExifDetailDialog(
            exif = state.exif,
            rawInfo = state.rawInfo,
            width = state.original?.width ?: 0,
            height = state.original?.height ?: 0,
            onDismiss = { showExifDialog = false }
        )
    }

    // 调整概览：列出当前所有偏离默认的改动，可一键全部重置
    if (showSummaryDialog) {
        val summary = com.example.lutdemo.core.params.EditSummary.of(state.params)
        AlertDialog(
            onDismissRequest = { showSummaryDialog = false },
            title = { Text("调整概览 · ${summary.changedCount} 项") },
            text = {
                if (summary.isEmpty) {
                    Text(
                        text = "当前没有任何改动，导出将直接复制原图（无损直出）。",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .height(320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        summary.items.groupBy { it.category }.forEach { (category, items) ->
                            Text(
                                text = category,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            items.forEach { item ->
                                Text(
                                    text = "· ${item.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (!summary.isEmpty) {
                    TextButton(onClick = {
                        showSummaryDialog = false
                        viewModel.resetParams()
                    }) { Text("全部重置") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSummaryDialog = false }) { Text("关闭") }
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

    // AI 服务设置：国内服务一键预设 / Gemini 免费 Key / 任意 OpenAI 兼容端点（本地 Ollama 等）
    if (state.showAiSettings) {
        var cfg by remember(state.aiConfig) { mutableStateOf(state.aiConfig) }
        val matchedPreset = com.example.lutdemo.core.ai.AiProviderPresets.match(cfg)
        AlertDialog(
            onDismissRequest = viewModel::dismissAiSettings,
            title = { Text("AI 服务设置") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChipSelector(
                        options = AiProvider.entries.map { it to it.label },
                        selected = cfg.provider,
                        onSelect = { cfg = cfg.copy(provider = it) }
                    )
                    if (cfg.provider == AiProvider.OPENAI_COMPATIBLE) {
                        Text(
                            text = "一键填入（国内直连 / 本地，点选后只需补 Key）：",
                            style = MaterialTheme.typography.labelMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            com.example.lutdemo.core.ai.AiProviderPresets.ALL.forEach { preset ->
                                FilterChip(
                                    selected = matchedPreset?.id == preset.id,
                                    onClick = {
                                        cfg = com.example.lutdemo.core.ai.AiProviderPresets.apply(cfg, preset)
                                    },
                                    label = { Text(preset.label + if (preset.free) "·免费" else "") }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = cfg.apiKey,
                        onValueChange = { cfg = cfg.copy(apiKey = it) },
                        label = { Text("API Key（可留空以使用离线顾问）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cfg.model,
                        onValueChange = { cfg = cfg.copy(model = it) },
                        label = { Text("模型名（可换同家其它模型）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (cfg.provider == AiProvider.OPENAI_COMPATIBLE) {
                        OutlinedTextField(
                            value = cfg.baseUrl,
                            onValueChange = { cfg = cfg.copy(baseUrl = it) },
                            label = { Text("端点，如 http://10.0.2.2:11434/v1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "模型支持图片输入（上传 1024px 预览）",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = cfg.sendImage,
                                onCheckedChange = { cfg = cfg.copy(sendImage = it) }
                            )
                        }
                        if (!cfg.sendImage) {
                            Text(
                                text = "纯文本模式：不上传任何图片，只发画面统计摘要，适合 deepseek-chat 等纯文本模型。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = when {
                            cfg.provider == AiProvider.GEMINI ->
                                "到 aistudio.google.com 免费申请 Key，存一次即可长期用；依次尝试 gemini-2.5-flash / 2.0-flash / 1.5-flash。" +
                                    "Key 只存本机，不随预设 / XMP / .cube 导出。"
                            matchedPreset != null ->
                                matchedPreset.keyHint + "。" + matchedPreset.note +
                                    "。Key 只存本机，不随预设 / XMP / .cube 导出。"
                            else ->
                                "兼容任何 OpenAI /chat/completions 端点（国内大模型、Ollama、LM Studio、vLLM、自建网关等）。" +
                                    "支持图片的模型只传长边 1024px 的压缩预览，原图与 RAW 不上传。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.saveAiSettings(cfg) }) { Text("保存") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = viewModel::clearAiKey) { Text("清除") }
                    TextButton(onClick = viewModel::dismissAiSettings) { Text("取消") }
                }
            }
        )
    }
}

/** 空态快速上手：只讲流程，不铺开编辑面板（加载图片后各面板自动出现） */
@Composable
private fun QuickStartCard() {
    SectionCard(title = "快速上手") {
        Text(
            text = "1. 选择图片（JPG / PNG / WebP），或用上方「导入 RAW」打开 ARW / DNG 等原始格式",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "2. 一键套用风格配方，或交给 AI 修图；光效 / 曲线 / 颜色等面板可逐项微调",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "3. 导出近无损 JPG / PNG / 16bit TIFF，也可批量导出或 AI 批量修图",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "加载图片后，预设 / 光效 / 曲线 / 颜色 / 混色 / 分级 / 局部 / 细节 / 效果 / 胶片 / 画框 / 裁剪 / 修复 / LUT / 水印 / AI 全部面板会在下方展开。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 首页空态：金边导入大卡 + RAW / LUT 次入口（设计稿首页结构，一屏讲清流程） */
@Composable
private fun HomeEmpty(onPickImage: () -> Unit, onPickRaw: () -> Unit, onPickLut: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onPickImage)
            .semantics { contentDescription = "选择图片开始修图" },
        shape = RoundedCornerShape(22.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(cs.surfaceVariant, cs.surface)))
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cs.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text("＋", color = cs.primary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "导入照片，开始修图",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "JPG · PNG · WebP · RAW（ARW / DNG / CR3…）\n16bit 解码 · 机内白平衡 · 近无损导出",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Text("→", color = cs.primary, fontSize = 18.sp)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HomeQuickCard("导入 RAW", "索尼 ARW 全系无损", Modifier.weight(1f), onPickRaw)
        HomeQuickCard("导入 LUT", ".cube · 内置 40+ 风格", Modifier.weight(1f), onPickLut)
    }
}

/** 首页次入口小卡 */
@Composable
private fun HomeQuickCard(title: String, sub: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = cs.primary)
            Spacer(Modifier.height(3.dp))
            Text(sub, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}

/** 预览下方的一行 EXIF 摘要（点击查看完整参数） */
@Composable
private fun ExifSummary(exif: ExifInfo?, onClick: () -> Unit) {
    val parts = listOfNotNull(
        exif?.model,
        exif?.lens,
        exif?.apertureText,
        exif?.shutterText,
        exif?.isoText,
        exif?.focalText,
        exif?.dateTimeText
    )
    val text = if (parts.isEmpty()) "查看 EXIF 信息" else parts.joinToString("  ·  ")
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    )
}

/** 完整 EXIF / RAW 信息弹窗 */
@Composable
private fun ExifDetailDialog(
    exif: ExifInfo?,
    rawInfo: RawInfo?,
    width: Int,
    height: Int,
    onDismiss: () -> Unit
) {
    val rows = ArrayList<Pair<String, String>>()
    if (width > 0 && height > 0) rows += "当前预览尺寸" to "$width × $height"
    rawInfo?.let { info ->
        rows += "来源" to "RAW · ${info.kind}"
        rows += "解码方式" to if (info.nativeDecode) "原生解码（LibRaw / 去马赛克）" else "内嵌 JPEG 预览"
        if (info.rawWidth != null && info.rawHeight != null) {
            rows += "RAW 画幅" to "${info.rawWidth} × ${info.rawHeight}"
        }
        if (info.nativeDecode) rows += "编辑分辨率" to "${info.previewWidth} × ${info.previewHeight}"
        info.wbKelvin?.let { kelvin ->
            rows += "机内白平衡（估算）" to "≈ ${kelvin}K"
        }
    }
    if (exif != null) {
        exif.make?.let { rows += "品牌" to it }
        exif.model?.let { rows += "机型" to it }
        exif.lens?.let { rows += "镜头" to it }
        exif.fNumber?.let { rows += "光圈" to "f/${trimDecimal(it)}" }
        exif.exposureTime?.let { rows += "快门" to (exif.shutterText ?: "—") }
        exif.iso?.let { rows += "ISO" to it.toString() }
        exif.focalLength?.let { rows += "焦距" to "${it.roundToInt()}mm" }
        exif.dateTime?.let { rows += "拍摄时间" to it }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("EXIF / 文件信息") },
        text = {
            if (rows.isEmpty()) {
                Text("这张图片没有可读取的 EXIF 信息", style = MaterialTheme.typography.bodySmall)
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.height(320.dp).verticalScroll(rememberScrollState())
                ) {
                    rows.forEach { (label, value) ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.42f)
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(0.58f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

private fun trimDecimal(v: Double): String =
    if (v == v.roundToInt().toDouble()) v.roundToInt().toString() else String.format(java.util.Locale.US, "%.1f", v)

/** 导出 / 批量导出共用的选项对话框：格式、JPG 质量、长边、命名模板、子目录、EXIF / GPS / 4:4:4 */
@Composable
private fun ExportDialog(
    title: String,
    confirmLabel: String,
    note: String,
    initial: ExportSettings,
    onDismiss: () -> Unit,
    onConfirm: (ExportSettings) -> Unit
) {
    var format by remember { mutableStateOf(initial.format) }
    var quality by remember { mutableStateOf(initial.quality.toFloat()) }
    var keepExif by remember { mutableStateOf(initial.keepExif) }
    var keepGps by remember { mutableStateOf(initial.keepGps) }
    var longEdge by remember { mutableStateOf(initial.longEdge) }
    var pattern by remember { mutableStateOf(initial.fileNamePattern) }
    var subFolder by remember { mutableStateOf(initial.subFolder) }
    var jpeg444 by remember { mutableStateOf(initial.jpeg444) }

    val isJpeg = format == ImageExporter.Format.JPEG
    val isTiff = format == ImageExporter.Format.TIFF

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .height(430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                ChipSelector(
                    options = listOf(
                        ImageExporter.Format.JPEG to "JPG",
                        ImageExporter.Format.PNG to "PNG（无损 8bit）",
                        ImageExporter.Format.TIFF to "TIFF（无损 16bit）"
                    ),
                    selected = format,
                    onSelect = { format = it }
                )
                if (isJpeg) {
                    AdjustSlider(
                        label = "JPG 质量",
                        value = quality,
                        valueRange = 0f..100f,
                        valueText = quality.roundToInt().toString(),
                        onChange = { quality = it }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = jpeg444, onCheckedChange = { jpeg444 = it })
                        Text(
                            text = "4:4:4 色度（不降采样，画质更好）",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
                // 长边尺寸
                ChipSelector(
                    options = listOf(
                        0 to "原尺寸",
                        4096 to "长边 4096",
                        2048 to "长边 2048",
                        1080 to "长边 1080"
                    ),
                    selected = longEdge,
                    onSelect = { longEdge = it }
                )
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("文件命名模板") },
                    supportingText = {
                        Text("{name} {date} {time} {model} {lens} {width} {height} {iso} {seq}", style = MaterialTheme.typography.labelSmall)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subFolder,
                    onValueChange = { subFolder = it },
                    label = { Text("相册子目录（Pictures/…）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = keepExif,
                        onCheckedChange = { keepExif = it },
                        enabled = isJpeg
                    )
                    Text(
                        text = if (isTiff) "TIFF 已内嵌基础拍摄参数（无法写完整 EXIF）" else "保留原始 EXIF",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = keepGps,
                        onCheckedChange = { keepGps = it },
                        enabled = isJpeg && keepExif
                    )
                    Text(
                        text = "保留 GPS 位置信息（默认剥离，保护隐私）",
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
                    text = "保存位置：相册 Pictures/" + subFolder.ifBlank { "LUTDemo" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    ExportSettings(
                        format = format,
                        quality = quality.roundToInt(),
                        keepExif = keepExif,
                        keepGps = keepGps && keepExif && isJpeg,
                        longEdge = longEdge,
                        fileNamePattern = pattern,
                        subFolder = subFolder,
                        jpeg444 = jpeg444
                    )
                )
            }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/**
 * AI 批量修图选项：每张图独立分析的任务、指令、方案强度、离线/云端、多候选与基线。
 *
 * 确认后先走通用导出设置对话框，再打开系统多选；选图方式与相册 / SAF 两种来源对应，
 * 因此批量链路能同时覆盖普通图片和索尼 ARW 等 RAW 容器。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AiBatchDialog(
    initial: AiBatchOptions,
    config: AiConfig,
    onDismiss: () -> Unit,
    onConfirm: (AiBatchOptions, Boolean) -> Unit
) {
    var task by remember { mutableStateOf(initial.effectiveTask) }
    var instruction by remember { mutableStateOf(initial.instruction) }
    var strength by remember { mutableStateOf(initial.strengthClamped) }
    var offlineOnly by remember { mutableStateOf(initial.offlineOnly) }
    var everyVariant by remember { mutableStateOf(initial.everyVariant) }
    var neutralBase by remember { mutableStateOf(initial.neutralBase) }
    var rawMode by remember { mutableStateOf(false) }
    val current = AiBatchOptions(
        task = task,
        instruction = instruction,
        strength = strength,
        offlineOnly = offlineOnly,
        everyVariant = everyVariant,
        neutralBase = neutralBase
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 批量修图") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .height(430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "每张图会单独分析、单独生成一套参数，再各自全尺寸导出；不是把同一套参数套到所有图上。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ChipSelector(
                    options = listOf(
                        AiTask.AUTO to AiTask.AUTO.label,
                        AiTask.INSTRUCTION to AiTask.INSTRUCTION.label,
                        AiTask.STYLES to AiTask.STYLES.label
                    ),
                    selected = task,
                    onSelect = { task = it }
                )
                if (task == AiTask.INSTRUCTION) {
                    OutlinedTextField(
                        value = instruction,
                        onValueChange = { instruction = it.take(200) },
                        label = { Text("对每张图都执行同一句指令") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AiPrompt.QUICK_INSTRUCTIONS.take(6).forEach { text ->
                            FilterChip(
                                selected = instruction == text,
                                onClick = { instruction = text },
                                label = { Text(text) }
                            )
                        }
                    }
                }
                AdjustSlider(
                    label = "AI 方案强度",
                    value = strength,
                    valueRange = 0f..1f,
                    valueText = "${(strength * 100).roundToInt()}%",
                    onChange = { strength = it }
                )
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = offlineOnly, onCheckedChange = { offlineOnly = it })
                    Text(
                        text = "仅用离线顾问（零网络、零额度消耗）",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = everyVariant,
                        onCheckedChange = { everyVariant = it },
                        enabled = task == AiTask.STYLES
                    )
                    Text(
                        text = "风格候选时每套方案各导出一份（最多 3 份/张）",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = !neutralBase, onCheckedChange = { neutralBase = !it })
                    Text(
                        text = "叠加到当前编辑参数（默认从中性参数起算）",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = rawMode, onCheckedChange = { rawMode = it })
                    Text(
                        text = "用文件选择器多选 RAW（ARW / CR3 / DNG 等）",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Text(
                    text = AiBatchPlanner.describe(current, config),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "下一步设置导出格式与命名；处理中顶部会显示进度、模型与离线次数，可随时取消。" +
                        "云端服务没配好或请求失败时自动降级为离线顾问，不会中断整批。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current, rawMode) }) { Text("下一步") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
