package com.example.lutdemo.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.ImageProcessManager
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

    /** 加载 assets 里的示例 LUT，方便没有素材时验证链路 */
    fun onSampleLutSelected() {
        viewModelScope.launch {
            runCatching { manager.importLutFromAssets("luts/sample_warm.cube") }
                .onSuccess { imported ->
                    _state.update {
                        it.copy(
                            params = it.params.copy(lutPath = imported.path, lutStrength = 1f),
                            message = "已加载示例 LUT"
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(message = "示例 LUT 加载失败：${error.message}") }
                }
        }
    }

    /** 移除当前 LUT */
    fun clearLut() {
        _state.update { it.copy(params = it.params.copy(lutPath = null, lutStrength = 1f)) }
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
