package com.example.lutdemo.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.lutdemo.CrashReporter
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.ImageProcessManager
import com.example.lutdemo.core.ai.AiKeyStore
import com.example.lutdemo.core.ai.GeminiRetoucher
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

/**
 * Demo 页面的 ViewModel。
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

    /** 重新生成内置风格缩略图（底图优先用当前照片） */
    private suspend fun refreshLutPreviews() {
        if (builtInLuts.isEmpty()) return
        val thumbs = runCatching {
            manager.lutThumbnails(builtInLuts.map { it.lut }, 160, previewSource)
        }.getOrNull() ?: return
        val previews = builtInLuts.mapIndexed { index, item ->
            LutPreview(item.preset.id, item.preset.name, item.path, thumbs.getOrNull(index))
        }
        _state.update { it.copy(lutPreviews = previews) }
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
                    previewSource = loaded.bitmap
                    exif = loaded.exif
                    sourceUri = uri
                    _state.update {
                        it.copy(
                            imageUri = uri,
                            original = loaded.bitmap,
                            processed = null,
                            exif = loaded.exif,
                            isLoading = false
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

    /** 用户选中一个 .cube 文件 */
    fun onLutSelected(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            runCatching { manager.importLut(uri) }
                .onSuccess { imported ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            params = it.params.copy(lutPath = imported.path, lutStrength = 1f),
                            message = "已加载 LUT：${imported.name}（${imported.lut.size}³）"
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(isLoading = false, message = "LUT 解析失败：${error.message}")
                    }
                }
        }
    }

    /** 移除当前 LUT */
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

    /** 真正调用 Gemini 并把结果套到参数上 */
    private fun runAiRetouch() {
        val source = previewSource ?: return
        val key = AiKeyStore.get(getApplication<Application>()) ?: return
        viewModelScope.launch {
            _state.update { it.copy(aiLoading = true) }
            runCatching { GeminiRetoucher.analyze(key, source) }
                .onSuccess { suggestion ->
                    val matched = builtInLuts.firstOrNull { it.preset.id == suggestion.lutId }
                    _state.update { current ->
                        current.copy(
                            aiLoading = false,
                            aiSummary = buildString {
                                append(suggestion.summary)
                                if (suggestion.scene.isNotBlank()) append("（").append(suggestion.scene).append("）")
                            },
                            params = current.params.copy(
                                lutPath = matched?.path ?: current.params.lutPath,
                                lutStrength = if (matched != null) 0.9f else current.params.lutStrength,
                                adjustments = suggestion.adjustments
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

    /** 重置所有参数（含 LUT 与水印） */
    fun resetParams() {
        _state.update { it.copy(params = EditParams()) }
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
                    postMessage("已保存：Pictures/LUTDemo/${result.displayName}")
                }
                .onFailure { error ->
                    postMessage("导出失败：${error.message}")
                }
            _state.update { it.copy(isExporting = false) }
        }
    }

    // ---------------------------------------------------------------- 内部

    /** 用当前参数重算预览图；被取消时丢弃结果 */
    private suspend fun renderPreview(params: EditParams) {
        val source = previewSource ?: return
        val rendered = runCatching { manager.renderPreview(source, params, exif) }.getOrNull()
            ?: return
        currentCoroutineContext().ensureActive()
        _state.update { it.copy(processed = rendered) }
    }

    /** 一次性消息：UI 展示后调用 [consumeMessage] 清除 */
    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun postMessage(text: String) {
        _state.update { it.copy(message = text) }
    }
}
