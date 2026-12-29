package com.example.lutdemo.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.lutdemo.CrashReporter
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.ImageProcessManager
import com.example.lutdemo.core.ai.AiKeyStore
import com.example.lutdemo.core.ai.GeminiRetoucher
import com.example.lutdemo.core.analyze.PhotoAnalyzer
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.PresetStore
import com.example.lutdemo.core.watermark.WatermarkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 页面 ViewModel。
 *
 * 职责：把 UI 事件翻译成 [ImageProcessManager] 调用，并维护可渲染的状态。
 * 参数变化 → 防抖 100ms → 后台重算预览，保证拖滑块时不卡顿也不排队。
 */
class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val manager = ImageProcessManager(application)
    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    /** 编辑用的预览位图（不可变，每次渲染都复制一份再处理） */
    private var previewSource: Bitmap? = null
    private var exif: ExifInfo? = null
    private var sourceUri: Uri? = null

    /** 内置风格 LUT（启动时加载，AI 返回的 lut id 也从这里映射） */
    private var builtInLuts: List<ImageProcessManager.BuiltInLut> = emptyList()

    init {
        // 参数变化后延迟 100ms 再渲染，连续拖动滑块只会渲染最后一次
        viewModelScope.launch {
            _state.map { it.params }
                .distinctUntilChanged()
                .collectLatest { params ->
                    delay(100)
                    renderPreview(params)
                }
        }
        // 上次崩溃日志（有的话弹窗展示）
        val app = getApplication<Application>()
        _state.update { it.copy(crashLog = CrashReporter.last(app)) }
        // 内置风格 LUT：先用渐变色卡出缩略图，选图后再换成真实照片
        viewModelScope.launch {
            builtInLuts = manager.loadBuiltInLuts()
            refreshLutPreviews()
        }
    }

    // ---------------------------------------------------------------- 页面切换

    /** 首页 → 编辑器（没选图时也会进入，画布显示导入引导） */
    fun openEditor() {
        _state.update { it.copy(route = EditorRoute.EDITOR) }
    }

    /** 编辑器 → 首页（保留已加载的照片，再次进入无需重新解码） */
    fun backHome() {
        _state.update { it.copy(route = EditorRoute.HOME) }
    }

    /** 重新生成内置风格缩略图（底图优先用当前照片）；原图格用未调色底图 */
    private suspend fun refreshLutPreviews() {
        if (builtInLuts.isEmpty()) return
        val thumbs = runCatching {
            manager.lutThumbnails(builtInLuts.map { it.lut }, 160, previewSource)
        }.getOrNull() ?: return
        val previews = builtInLuts.mapIndexed { index, item ->
            LutPreview(item.preset.id, item.preset.name, item.path, thumbs.getOrNull(index))
        }
        val original = previewSource?.let { manager.originalThumbnail(it, 160) }
        val oldOriginal = _state.value.originalThumb
        _state.update { it.copy(lutPreviews = previews, originalThumb = original) }
        recycle(oldOriginal)
    }

    /** 点选内置风格 */
    fun applyLut(path: String) {
        _state.update { it.copy(params = it.params.copy(lutPath = path, lutStrength = 1f)) }
    }

    // ---------------------------------------------------------------- 图片 / LUT

    /** 用户从相册或文件选择器选中一张图片 */
    fun onImageSelected(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            runCatching { manager.loadForEditing(uri) }
                .onSuccess { loaded ->
                    val oldSource = previewSource
                    val oldState = _state.value
                    previewSource = loaded.bitmap
                    exif = loaded.exif
                    sourceUri = uri
                    val name = queryDisplayName(uri)
                    val thumb = makeThumb(loaded.bitmap)
                    // 回收上一张图的预览位图（原图格缩略图与效果图）
                    recycle(oldSource)
                    recycle(oldState.processed)
                    recycle(oldState.originalThumb)
                    _state.update { current ->
                        current.copy(
                            route = EditorRoute.EDITOR,
                            imageUri = uri,
                            imageName = name,
                            imageWidth = loaded.fullWidth,
                            imageHeight = loaded.fullHeight,
                            original = loaded.bitmap,
                            processed = null,
                            exif = loaded.exif,
                            isLoading = false,
                            // 换图后清掉上一次的 AI 结果与加载态
                            aiLoading = false,
                            aiResult = null,
                            // 旧图的体检评分与分析态一并清掉
                            analyzing = false,
                            photoScore = null,
                            recent = (listOf(RecentEdit(uri, name, thumb)) + current.recent)
                                .distinctBy { it.uri }
                                .take(MAX_RECENT)
                        )
                    }
                    renderPreview(_state.value.params)
                    refreshLutPreviews()
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(isLoading = false, message = "图片加载失败：${error.message}")
                    }
                }
        }
    }

    /** 首页点「最近编辑」里的缩略图：直接重新加载那张图 */
    fun openRecent(item: RecentEdit) {
        if (item.uri == sourceUri) {
            openEditor()
        } else {
            onImageSelected(item.uri)
        }
    }

    /** 用户选中一个 .cube 文件 */
    fun onLutSelected(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            runCatching { manager.importLut(uri) }
                .onSuccess { imported ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            // 外部 LUT 换入后，之前的 AI 推荐结果已失效
                            aiLoading = false,
                            aiResult = null,
                            params = it.params.copy(lutPath = imported.path, lutStrength = 1f),
                            message = "已加载 LUT：${imported.name}（${imported.lut.size}³）"
                        )
                    }
                    refreshLutPreviews()
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(isLoading = false, message = "LUT 解析失败：${error.message}")
                    }
                }
        }
    }

    /** 移除当前 LUT（胶片条第一格「原图」） */
    fun clearLut() {
        _state.update { it.copy(params = it.params.copy(lutPath = null, lutStrength = 1f)) }
    }

    // ---------------------------------------------------------------- AI 修图

    /**
     * AI 自动修图入口：
     * - 没配 Key → 弹窗让用户填（免费 Key，存本地）
     * - 有 Key → 分析当前照片并直接套用推荐参数 + 推荐 LUT
     */
    fun onAiRetouch() {
        if (previewSource == null) {
            postMessage("请先选择一张图片")
            return
        }
        if (AiKeyStore.get(getApplication<Application>()) == null) {
            _state.update { it.copy(showAiKeyDialog = true) }
            return
        }
        runAiRetouch()
    }

    /** 用户填完 Key：保存并立即跑一次 */
    fun submitAiKey(key: String) {
        if (key.isBlank()) {
            postMessage("Key 不能为空")
            return
        }
        AiKeyStore.save(getApplication<Application>(), key)
        _state.update { it.copy(showAiKeyDialog = false) }
        runAiRetouch()
    }

    fun dismissAiKeyDialog() {
        _state.update { it.copy(showAiKeyDialog = false) }
    }

    /** 首页「AI Key 设置」入口：打开弹窗修改 Key */
    fun showAiKeyDialog() {
        _state.update { it.copy(showAiKeyDialog = true) }
    }

    /** 真正调用 Gemini 并把结果套到参数上 */
    private fun runAiRetouch() {
        val source = previewSource ?: return
        val key = AiKeyStore.get(getApplication<Application>()) ?: return
        viewModelScope.launch {
            _state.update { it.copy(aiLoading = true) }
            runCatching { GeminiRetoucher.analyze(key, source) }
                .onSuccess { suggestion ->
                    val matched = builtInLuts.firstOrNull { it.preset.id == suggestion.lutId }
                    val adj = suggestion.adjustments
                    _state.update { current ->
                        current.copy(
                            aiLoading = false,
                            aiResult = AiResult(
                                scene = suggestion.scene.ifBlank { "自动识别" },
                                summary = suggestion.summary,
                                lutName = matched?.preset?.name,
                                tags = buildList {
                                    matched?.preset?.name?.let { add("LUT · $it") }
                                    add("亮度 ${signed(adj.brightness)}")
                                    add("对比度 ${signed(adj.contrast)}")
                                    add("色温 ${signed(adj.temperature)}")
                                    if (adj.vignette > 0f) add("暗角 ${adj.vignette.toInt()}")
                                }
                            ),
                            params = current.params.copy(
                                lutPath = matched?.path ?: current.params.lutPath,
                                lutStrength = if (matched != null) 0.9f else current.params.lutStrength,
                                adjustments = adj
                            )
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(aiLoading = false, message = "AI 修图失败：${error.message}")
                    }
                }
        }
    }

    // ---------------------------------------------------------------- 崩溃日志

    /** 关掉崩溃日志弹窗并清除记录 */
    fun consumeCrashLog() {
        CrashReporter.clear(getApplication<Application>())
        _state.update { it.copy(crashLog = null) }
    }

    // ---------------------------------------------------------------- 参数

    /** LUT 强度 0f..1f */
    fun setLutStrength(value: Float) {
        _state.update { it.copy(params = it.params.copy(lutStrength = value)) }
    }

    /** 修改任意基础调色参数 */
    fun updateAdjustments(block: (Adjustments) -> Adjustments) {
        _state.update {
            it.copy(params = it.params.copy(adjustments = block(it.params.adjustments)))
        }
    }

    /** 修改水印配置 */
    fun updateWatermark(block: (WatermarkConfig) -> WatermarkConfig) {
        _state.update {
            it.copy(params = it.params.copy(watermark = block(it.params.watermark)))
        }
    }

    /** 重置调色与水印（保留当前 LUT） */
    fun resetAdjustments() {
        _state.update {
            it.copy(
                params = it.params.copy(
                    adjustments = Adjustments(),
                    watermark = it.params.watermark.copy(mode = com.example.lutdemo.core.watermark.WatermarkMode.NONE)
                )
            )
        }
    }

    // ---------------------------------------------------------------- 传统算法分析

    /** 一键自动增强：分析原片并直接套用一套保守的建议参数（保留当前 LUT 与水印） */
    fun autoEnhance() {
        val source = previewSource ?: run {
            postMessage("请先选择一张图片")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(analyzing = true) }
            val result = withContext(Dispatchers.Default) {
                runCatching { PhotoAnalyzer.analyze(source) }.getOrNull()
            }
            _state.update { current ->
                result?.let {
                    current.copy(
                        analyzing = false,
                        photoScore = it.score,
                        params = current.params.copy(adjustments = it.suggested)
                    )
                } ?: current.copy(analyzing = false, message = "分析失败：图片无法读取")
            }
        }
    }

    /** 照片体检：只出评分与弱项提示，不改当前参数 */
    fun analyzePhoto() {
        val source = previewSource ?: run {
            postMessage("请先选择一张图片")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(analyzing = true) }
            val result = withContext(Dispatchers.Default) {
                runCatching { PhotoAnalyzer.analyze(source) }.getOrNull()
            }
            _state.update { current ->
                result?.let { current.copy(analyzing = false, photoScore = it.score) }
                    ?: current.copy(analyzing = false, message = "分析失败：图片无法读取")
            }
        }
    }

    // ---------------------------------------------------------------- 预设

    /** 把当前参数存成 JSON 预设文件 */
    fun savePreset() {
        viewModelScope.launch {
            val file = PresetStore.defaultFile(getApplication<Application>().filesDir)
            runCatching {
                withContext(Dispatchers.IO) { PresetStore.save(file, _state.value.params) }
            }.onSuccess {
                postMessage("参数已保存为预设：${file.name}")
            }.onFailure {
                postMessage("预设保存失败：${it.message}")
            }
        }
    }

    /** 从预设文件恢复参数 */
    fun loadPreset() {
        viewModelScope.launch {
            val file = PresetStore.defaultFile(getApplication<Application>().filesDir)
            val loaded = withContext(Dispatchers.IO) { PresetStore.load(file) }
            if (loaded == null) {
                postMessage("还没有保存过预设")
            } else {
                _state.update { it.copy(params = loaded) }
                postMessage("预设已载入")
            }
        }
    }

    // ---------------------------------------------------------------- 导出

    /** 导出到系统相册 */
    fun export(format: ImageExporter.Format, quality: Int, keepExif: Boolean) {
        val uri = sourceUri
        if (uri == null) {
            postMessage("请先选择一张图片")
            return
        }
        val params = _state.value.params
        val exifInfo = exif
        viewModelScope.launch {
            _state.update { it.copy(isExporting = true) }
            runCatching { manager.export(uri, params, exifInfo, format, quality, keepExif) }
                .onSuccess { result ->
                    postMessage("已保存到相册 · ${result.displayName}")
                }
                .onFailure { error ->
                    postMessage("导出失败：${error.message}")
                }
            _state.update { it.copy(isExporting = false) }
        }
    }

    // ---------------------------------------------------------------- 内部

    /** 用当前参数重算预览图；被取消时丢弃结果；旧效果图回收 */
    private suspend fun renderPreview(params: EditParams) {
        val source = previewSource ?: return
        val rendered = runCatching { manager.renderPreview(source, params, exif) }.getOrNull()
            ?: return
        currentCoroutineContext().ensureActive()
        val oldProcessed = _state.value.processed
        _state.update { it.copy(processed = rendered) }
        if (oldProcessed != null && oldProcessed != rendered) recycle(oldProcessed)
    }

    /** 安全回收位图（已回收 / 异常都忽略） */
    private fun recycle(bitmap: Bitmap?) {
        runCatching { bitmap?.takeIf { !it.isRecycled }?.recycle() }
    }

    /** 一次性消息：UI 展示后调用 [consumeMessage] 清除 */
    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun postMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    /** 查询相册 Uri 的文件名 */
    private fun queryDisplayName(uri: Uri): String = runCatching {
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull() ?: "IMG_${System.currentTimeMillis()}.jpg"

    /** 正方形小缩略图，供首页「最近编辑」网格使用（只占几百 KB 内存） */
    private fun makeThumb(source: Bitmap): Bitmap? = runCatching {
        val side = minOf(source.width, source.height)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        Bitmap.createBitmap(source, x, y, side, side)
            .let { Bitmap.createScaledBitmap(it, THUMB_SIZE, THUMB_SIZE, true) }
    }.getOrNull()

    /** 带正负号的数值文本，例如 +12 / -4 */
    private fun signed(value: Float): String =
        String.format(Locale.US, "%s%d", if (value >= 0) "+" else "", value.toInt())

    private companion object {
        /** 首页最多显示几条最近记录 */
        const val MAX_RECENT = 8

        /** 最近编辑缩略图边长 */
        const val THUMB_SIZE = 240
    }
}
