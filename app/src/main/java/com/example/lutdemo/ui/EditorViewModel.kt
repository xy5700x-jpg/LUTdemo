package com.example.lutdemo.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.lutdemo.CrashReporter
import com.example.lutdemo.core.ExifInfo
import com.example.lutdemo.core.GeometryTransformer
import com.example.lutdemo.core.ImageProcessManager
import com.example.lutdemo.core.adjust.ColorMatcher
import com.example.lutdemo.core.adjust.HealProcessor
import com.example.lutdemo.core.adjust.WhiteBalancePicker
import com.example.lutdemo.core.ai.AiKeyStore
import com.example.lutdemo.core.ai.GeminiRetoucher
import com.example.lutdemo.core.export.ImageExporter
import com.example.lutdemo.core.image.Histogram
import com.example.lutdemo.core.image.HistogramData
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.BrushStamp
import com.example.lutdemo.core.params.ColorGrading
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.Draft
import com.example.lutdemo.core.params.DraftStore
import com.example.lutdemo.core.params.FilmEffects
import com.example.lutdemo.core.params.FrameConfig
import com.example.lutdemo.core.params.HealSpot
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import com.example.lutdemo.core.params.PresetPackage
import com.example.lutdemo.core.params.Snapshot
import com.example.lutdemo.core.params.SnapshotStore
import com.example.lutdemo.core.params.CurveChannel
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.Geometry
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.core.params.IDENTITY_CURVE_POINTS
import com.example.lutdemo.core.params.PresetStore
import com.example.lutdemo.core.params.Recipe
import com.example.lutdemo.core.params.Recipes
import com.example.lutdemo.core.params.ToneCurve
import com.example.lutdemo.core.watermark.WatermarkConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Demo 页面的 ViewModel。
 *
 * 职责：把 UI 事件翻译成 [ImageProcessManager] 调用，并维护可渲染的状态。
 * 参数变化 → 防抖 100ms → 后台重算预览，保证拖滑块时不卡顿也不排队。
 *
 * v2 新增：
 * - 撤销 / 重做（参数快照栈，滑块连续拖动按时间合并成一步）
 * - 曲线 / 混色 / 色彩分级 / 颗粒等新参数的统一入口
 * - 白平衡吸管取样、直方图统计
 * - 内置风格配方、预设文件导入导出
 * - 批量导出（顺序处理、可取消、进度展示）
 */
class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val manager = ImageProcessManager(application)
    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    /** 原始预览位图（未做几何变换） */
    private var previewSource: Bitmap? = null
    private var exif: ExifInfo? = null
    private var sourceUri: Uri? = null

    /** 按当前几何参数变换后的底图缓存（避免每次渲染重复旋转/翻转） */
    private var baseBitmap: Bitmap? = null
    private var baseGeometry: Geometry? = null
    private var baseHeal: List<HealSpot>? = null
    private var baseSource: Bitmap? = null

    /** 局部蒙版 id 自增 */
    private var nextMaskId = 1L

    /** 上次未完成草稿（等待用户确认恢复） */
    private var pendingDraft: Draft? = null

    /** 直方图统计的临时缓冲，避免每次渲染都分配大数组 */
    private var histogramBuffer = IntArray(0)

    /** 内置风格 LUT（启动时加载，AI 返回的 lut id 与配方也从这里映射） */
    private var builtInLuts: List<ImageProcessManager.BuiltInLut> = emptyList()

    /** 撤销 / 重做栈 */
    private val undoStack = ArrayDeque<EditParams>()
    private val redoStack = ArrayDeque<EditParams>()
    private var lastHistoryAt = 0L

    /** 批量导出任务 */
    private var batchJob: Job? = null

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
        // 参数 / 图片变化后延迟 800ms 自动保存草稿
        viewModelScope.launch {
            _state.map { it.params to it.imageUri }
                .distinctUntilChanged()
                .collectLatest { (params, uri) ->
                    delay(800)
                    saveDraft(uri, params)
                }
        }
        // 上次崩溃日志（有的话弹窗展示）
        val app = getApplication<Application>()
        _state.update { it.copy(crashLog = CrashReporter.last(app)) }
        // 命名快照与未完成草稿
        _state.update { it.copy(snapshots = SnapshotStore.load(snapshotFile())) }
        val draft = DraftStore.load(draftFile())
        if (draft != null) {
            pendingDraft = draft
            _state.update { it.copy(draftAvailable = true) }
        }
        // 内置风格 LUT：先用渐变色卡出缩略图，选图后再换成真实照片
        viewModelScope.launch {
            builtInLuts = manager.loadBuiltInLuts()
            refreshLutPreviews()
        }
    }

    /** 重新生成内置风格缩略图（底图优先用当前照片） */
    private suspend fun refreshLutPreviews() {
        if (builtInLuts.isEmpty()) return
        val source = previewSource
        val thumbs = runCatching {
            manager.lutThumbnails(builtInLuts.map { it.lut }, 160, source)
        }.getOrNull() ?: return
        val originalThumb = runCatching { manager.originalThumbnail(source, 160) }.getOrNull()
        val previews = builtInLuts.mapIndexed { index, item ->
            LutPreview(
                id = item.preset.id,
                name = item.preset.name,
                path = item.path,
                thumb = thumbs.getOrNull(index),
                group = item.preset.group,
                subtitle = item.preset.subtitle
            )
        }
        _state.update { it.copy(lutPreviews = previews, lutOriginalThumb = originalThumb) }
    }

    // ---------------------------------------------------------------- 参数与历史

    /**
     * 统一的参数修改入口：负责记录撤销历史、更新 canUndo/canRedo。
     *
     * @param recordHistory 是否记录历史（程序内部回放时传 false）
     */
    private fun setParams(newParams: EditParams, recordHistory: Boolean = true) {
        val current = _state.value.params
        if (newParams == current) return
        if (recordHistory) {
            val now = SystemClock.elapsedRealtime()
            // 连续拖动滑块 / 拖曲线时，450ms 内的变化合并成一步，避免撤销栈被刷爆
            val coalesce = now - lastHistoryAt < 450L && undoStack.isNotEmpty()
            if (!coalesce) {
                undoStack.addLast(current)
                while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
                lastHistoryAt = now
            }
            redoStack.clear()
        }
        _state.update {
            it.copy(
                params = newParams,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    /** 修改任意基础调色参数 */
    fun updateAdjustments(block: (Adjustments) -> Adjustments) {
        setParams(_state.value.params.copy(adjustments = block(_state.value.params.adjustments)))
    }

    /** 修改某条曲线（由曲线编辑器拖拽 / 加点触发） */
    fun updateCurve(channel: CurveChannel, points: List<CurvePoint>) {
        val curve = _state.value.params.toneCurve
        setParams(_state.value.params.copy(toneCurve = curve.withPoints(channel, points)))
    }

    /** 把某条曲线恢复为恒等 */
    fun resetCurve(channel: CurveChannel) {
        updateCurve(channel, IDENTITY_CURVE_POINTS)
    }

    /** 把四条曲线全部恢复为恒等 */
    fun resetToneCurve() {
        val current = _state.value.params
        setParams(current.copy(toneCurve = ToneCurve()))
    }

    /** 修改八色系混色中某个色系的调整量 */
    fun updateHsl(color: HslColor, block: (HslBand) -> HslBand) {
        val hsl = _state.value.params.hsl
        setParams(_state.value.params.copy(hsl = hsl.withBand(color, block(hsl.band(color)))))
    }

    /** 重置整个混色器 */
    fun resetHsl() {
        setParams(_state.value.params.copy(hsl = HslAdjustments.NEUTRAL))
    }

    /** 修改色彩分级 */
    fun updateColorGrading(block: (ColorGrading) -> ColorGrading) {
        val current = _state.value.params
        setParams(current.copy(colorGrading = block(current.colorGrading)))
    }

    /** 修改几何变换（旋转 / 翻转） */
    fun updateGeometry(block: (Geometry) -> Geometry) {
        val current = _state.value.params
        setParams(current.copy(geometry = block(current.geometry).normalized()))
    }

    /** LUT 强度 0f..1f */
    fun setLutStrength(value: Float) {
        setParams(_state.value.params.copy(lutStrength = value.coerceIn(0f, 1f)))
    }

    /** 修改水印配置 */
    fun updateWatermark(block: (WatermarkConfig) -> WatermarkConfig) {
        val current = _state.value.params
        setParams(current.copy(watermark = block(current.watermark)))
    }

    /** 修改局部蒙版、细节、胶片、画框参数 */
    fun updateDetail(block: (DetailAdjustments) -> DetailAdjustments) {
        val current = _state.value.params
        setParams(current.copy(detail = block(current.detail)))
    }

    fun updateFilm(block: (FilmEffects) -> FilmEffects) {
        val current = _state.value.params
        setParams(current.copy(film = block(current.film)))
    }

    fun updateFrame(block: (FrameConfig) -> FrameConfig) {
        val current = _state.value.params
        setParams(current.copy(frame = block(current.frame)))
    }

    /** 重置所有参数（含 LUT、曲线、几何、局部蒙版、修复与画框） */
    fun resetParams() {
        setParams(EditParams())
    }

    /** 仅重置调色参数，保留裁剪 / 修复 / 画框等构图类设置 */
    fun resetColorOnly() {
        val current = _state.value.params
        setParams(
            EditParams(
                geometry = current.geometry,
                watermark = current.watermark,
                frame = current.frame,
                healSpots = current.healSpots
            )
        )
    }

    /** 撤销 */
    fun undo() {
        val current = _state.value.params
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        lastHistoryAt = 0L
        _state.update {
            it.copy(
                params = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = true
            )
        }
    }

    /** 重做 */
    fun redo() {
        val current = _state.value.params
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        lastHistoryAt = 0L
        _state.update {
            it.copy(
                params = next,
                canUndo = true,
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    /** 是否处于「原图对比」长按之外的可撤销状态（UI 判断用） */
    val historySize: Int get() = undoStack.size

    // ---------------------------------------------------------------- 图片 / LUT

    /** 点选内置风格 */
    fun applyLut(path: String) {
        setParams(_state.value.params.copy(lutPath = path, lutStrength = 1f))
    }

    /** 用户从相册或文件选择器选中一张图片 */
    fun onImageSelected(uri: Uri) {
        loadImage(uri, presetParams = null)
    }

    /**
     * 用户从「导入 RAW」选择文件：先确认确实是 RAW 容器，再走和普通图片相同的加载流程。
     * （加载内部会走 RawLoader 解析元数据并优先原生解码）
     */
    fun onRawSelected(uri: Uri) {
        viewModelScope.launch {
            val isRaw = runCatching { manager.isRaw(uri) }.getOrDefault(false)
            if (isRaw) {
                loadImage(uri, presetParams = null)
            } else {
                postMessage("请选择 RAW 文件（支持 DNG / ARW / CR2 / CR3 / NEF / RAF / ORF / RW2 等）")
            }
        }
    }

    /**
     * 加载图片到编辑区。
     *
     * @param presetParams 非空表示从草稿恢复：完整套用保存的参数（含裁剪 / 修复 / 蒙版）；
     *                     为空表示新图：重置几何 / 修复 / 局部蒙版，保留全局调色参数方便套用
     */
    private fun loadImage(uri: Uri, presetParams: EditParams?) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            runCatching { manager.loadForEditing(uri) }
                .onSuccess { loaded ->
                    val previousBase = baseBitmap
                    previewSource = loaded.bitmap
                    baseBitmap = null
                    baseGeometry = null
                    baseHeal = null
                    baseSource = null
                    exif = loaded.exif
                    sourceUri = uri
                    // 换图后清空历史
                    undoStack.clear()
                    redoStack.clear()
                    lastHistoryAt = 0L
                    _state.update { state ->
                        val newParams = if (presetParams != null) {
                            presetParams
                        } else {
                            state.params.copy(
                                geometry = Geometry(),
                                healSpots = emptyList(),
                                localMasks = emptyList()
                            )
                        }
                        state.copy(
                            imageUri = uri,
                            original = loaded.bitmap,
                            sourcePreview = loaded.bitmap,
                            processed = null,
                            exif = loaded.exif,
                            rawInfo = loaded.rawInfo,
                            histogram = null,
                            isLoading = false,
                            canUndo = false,
                            canRedo = false,
                            selectedMaskId = null,
                            maskTapActive = false,
                            healMode = false,
                            draftAvailable = false,
                            params = newParams
                        )
                    }
                    if (previousBase != null && previousBase !== loaded.bitmap && !previousBase.isRecycled) {
                        previousBase.recycle()
                    }
                    renderPreview(_state.value.params)
                    refreshLutPreviews()
                    loaded.rawInfo?.let { info ->
                        postMessage("已载入 ${info.summary}")
                    }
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
                    _state.update { it.copy(isLoading = false) }
                    setParams(
                        _state.value.params.copy(lutPath = imported.path, lutStrength = 1f)
                    )
                    postMessage("已加载 LUT：${imported.name}（${imported.lut.size}³）")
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
        setParams(_state.value.params.copy(lutPath = null, lutStrength = 1f))
    }

    // ---------------------------------------------------------------- 配方

    /** 应用内置风格配方：解析 LUT 路径并保留当前水印与旋转，整体作为一步历史 */
    fun applyRecipe(recipe: Recipe) {
        val current = _state.value.params
        val lutPath = recipe.lutId?.let { id -> builtInLuts.firstOrNull { it.preset.id == id }?.path }
        if (recipe.lutId != null && lutPath == null) {
            postMessage("内置 LUT 还在加载，请稍后再试")
            return
        }
        val applied = recipe.params.copy(
            lutPath = lutPath ?: current.lutPath.takeIf { recipe.lutId == null },
            lutStrength = if (lutPath != null) recipe.params.lutStrength else current.lutStrength,
            watermark = current.watermark,
            geometry = current.geometry
        )
        if (applied == current) return
        undoStack.addLast(current)
        while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        redoStack.clear()
        lastHistoryAt = 0L
        _state.update { it.copy(params = applied, canUndo = true, canRedo = false) }
        postMessage("已应用配方：${recipe.name}")
    }

    // ---------------------------------------------------------------- 白平衡吸管 / 直方图

    /** 开关吸管取样模式 */
    fun toggleEyedropper() {
        _state.update { it.copy(eyedropperActive = !it.eyedropperActive) }
    }

    /**
     * 预览区取样：传入归一化坐标（0..1，相对画面本身），
     * 取 9×9 邻域平均 RGB 反推色温 / 色调并直接套用。
     */
    fun onPickColor(u: Float, v: Float) {
        val bitmap = _state.value.original ?: return
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return
        val cx = (u.coerceIn(0f, 1f) * (width - 1)).roundToInt()
        val cy = (v.coerceIn(0f, 1f) * (height - 1)).roundToInt()
        val radius = 4
        val left = (cx - radius).coerceAtLeast(0)
        val top = (cy - radius).coerceAtLeast(0)
        val right = (cx + radius).coerceAtMost(width - 1)
        val bottom = (cy + radius).coerceAtMost(height - 1)
        val w = right - left + 1
        val h = bottom - top + 1
        if (w <= 0 || h <= 0) return
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, left, top, w, h)
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var n = 0
        for (p in pixels) {
            if (((p ushr 24) and 0xFF) < 8) continue
            sumR += (p shr 16) and 0xFF
            sumG += (p shr 8) and 0xFF
            sumB += p and 0xFF
            n++
        }
        if (n == 0) return
        val suggestion = WhiteBalancePicker.suggest(
            sumR.toFloat() / n, sumG.toFloat() / n, sumB.toFloat() / n
        )
        val current = _state.value.params
        setParams(
            current.copy(
                adjustments = current.adjustments.copy(
                    temperature = suggestion.temperature,
                    tint = suggestion.tint
                )
            )
        )
        _state.update { it.copy(eyedropperActive = false) }
        postMessage(
            "白平衡已校准：色温 ${suggestion.temperature.roundToInt()} / 色调 ${suggestion.tint.roundToInt()}"
        )
    }

    /** 开关直方图显示 */
    fun toggleHistogram() {
        _state.update { it.copy(showHistogram = !it.showHistogram) }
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
                    _state.update { it.copy(aiLoading = false) }
                    val current = _state.value.params
                    setParams(
                        current.copy(
                            lutPath = matched?.path ?: current.lutPath,
                            lutStrength = if (matched != null) 0.9f else current.lutStrength,
                            adjustments = suggestion.adjustments
                        )
                    )
                    _state.update { s ->
                        s.copy(
                            aiSummary = buildString {
                                append(suggestion.summary)
                                if (suggestion.scene.isNotBlank()) append("（").append(suggestion.scene).append("）")
                            }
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

    // ---------------------------------------------------------------- 局部蒙版

    /** 新增一个局部蒙版并选中它 */
    fun addMask(type: MaskType) {
        val existing = _state.value.params.localMasks.size
        val mask = LocalMask(
            id = nextMaskId++,
            type = type,
            name = "${type.label} ${existing + 1}",
            adjustments = when (type) {
                MaskType.LINEAR -> com.example.lutdemo.core.params.LocalAdjustments(exposure = 20f)
                MaskType.RADIAL -> com.example.lutdemo.core.params.LocalAdjustments(exposure = 25f)
                MaskType.BRUSH -> com.example.lutdemo.core.params.LocalAdjustments(exposure = 25f)
            }
        )
        val current = _state.value.params
        setParams(current.copy(localMasks = current.localMasks + mask))
        _state.update { it.copy(selectedMaskId = mask.id, maskTapActive = false) }
    }

    /** 更新指定蒙版 */
    fun updateMask(id: Long, block: (LocalMask) -> LocalMask) {
        val current = _state.value.params
        val updated = current.localMasks.map { if (it.id == id) block(it) else it }
        setParams(current.copy(localMasks = updated))
    }

    /** 删除指定蒙版 */
    fun removeMask(id: Long) {
        val current = _state.value.params
        setParams(current.copy(localMasks = current.localMasks.filterNot { it.id == id }))
        _state.update {
            if (it.selectedMaskId == id) it.copy(selectedMaskId = null, maskTapActive = false) else it
        }
    }

    /** 选中某个蒙版（点击列表） */
    fun selectMask(id: Long) {
        _state.update {
            if (it.selectedMaskId == id) it.copy(selectedMaskId = null, maskTapActive = false)
            else it.copy(selectedMaskId = id, maskTapActive = false)
        }
    }

    /** 开关「在画面上取点」（径向设中心 / 画笔落笔） */
    fun toggleMaskTap() {
        _state.update { it.copy(maskTapActive = !it.maskTapActive) }
    }

    /** 调整画笔笔触半径 */
    fun setBrushRadius(radius: Float) {
        _state.update { it.copy(brushRadius = radius.coerceIn(0.01f, 0.4f)) }
    }

    /** 预览区取点：把归一化坐标应用到当前选中的蒙版 */
    fun onMaskTap(u: Float, v: Float) {
        val state = _state.value
        val id = state.selectedMaskId ?: return
        val mask = state.params.localMasks.firstOrNull { it.id == id } ?: return
        when (mask.type) {
            MaskType.RADIAL -> {
                updateMask(id) { it.copy(centerU = u, centerV = v) }
                postMessage("已设置蒙版中心")
            }
            MaskType.BRUSH -> {
                val stamp = BrushStamp(u = u, v = v, radius = state.brushRadius, strength = 1f)
                updateMask(id) { it.copy(stamps = it.stamps + stamp) }
            }
            MaskType.LINEAR -> {
                // 线性渐变：点按位置换算成渐变中心位置（沿当前角度投影）
                val rad = mask.angle * Math.PI.toFloat() / 180f
                val proj = (u - 0.5f) * kotlin.math.cos(rad) + (v - 0.5f) * kotlin.math.sin(rad) + 0.5f
                updateMask(id) { it.copy(position = proj.coerceIn(0f, 1f)) }
                postMessage("已设置渐变位置")
            }
        }
    }

    // ---------------------------------------------------------------- 修复笔

    /** 开关修复模式 */
    fun toggleHealMode() {
        _state.update { it.copy(healMode = !it.healMode) }
    }

    fun setHealRadius(percent: Float) {
        _state.update { it.copy(healRadiusPercent = percent.coerceIn(0.5f, 15f)) }
    }

    /**
     * 预览区点按修复：在目标点添加修复点，并自动选择附近较干净方向的取样源
     * （沿水平方向偏移 2.6 倍半径，优先选空间充足的一侧）。
     */
    fun onHealTap(u: Float, v: Float) {
        val state = _state.value
        val width = state.sourcePreview?.width ?: state.original?.width ?: return
        val height = state.sourcePreview?.height ?: state.original?.height ?: return
        if (width <= 0 || height <= 0) return
        val radiusPercent = state.healRadiusPercent
        val radiusPx = radiusPercent / 100f * minOf(width, height)
        val offsetPx = radiusPx * 2.6f

        var sourceU = u
        var sourceV = v
        var placed = false
        // 水平优先
        for (sign in listOf(1f, -1f)) {
            val candidate = u + sign * offsetPx / width
            if (candidate - radiusPx / width >= 0f && candidate + radiusPx / width <= 1f) {
                sourceU = candidate
                placed = true
                break
            }
        }
        // 垂直兜底
        if (!placed) {
            for (sign in listOf(1f, -1f)) {
                val candidate = v + sign * offsetPx / height
                if (candidate - radiusPx / height >= 0f && candidate + radiusPx / height <= 1f) {
                    sourceV = candidate
                    placed = true
                    break
                }
            }
        }
        if (!placed) {
            postMessage("这里离边缘太近，换一个位置试试")
            return
        }
        val spot = HealSpot(
            u = u.coerceIn(0f, 1f),
            v = v.coerceIn(0f, 1f),
            sourceU = sourceU,
            sourceV = sourceV,
            radiusPercent = radiusPercent,
            feather = 0.5f,
            strength = 1f
        )
        val current = state.params
        setParams(current.copy(healSpots = current.healSpots + spot))
    }

    /** 撤销最后一个修复点 */
    fun removeLastHeal() {
        val current = _state.value.params
        if (current.healSpots.isEmpty()) return
        setParams(current.copy(healSpots = current.healSpots.dropLast(1)))
    }

    /** 清空全部修复点 */
    fun clearHeal() {
        val current = _state.value.params
        if (current.healSpots.isEmpty()) return
        setParams(current.copy(healSpots = emptyList()))
    }

    // ---------------------------------------------------------------- 参考图追色

    /**
     * 参考图追色：分析参考图的明暗 / 色偏 / 对比度 / 饱和度，反推参数套用到当前图。
     * 只覆盖曝光、对比度、色温、色调、饱和度这五项，其余参数保持不变。
     */
    fun matchReference(uri: Uri) {
        val source = previewSource
        if (source == null) {
            postMessage("请先选择一张要调整的图片")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(referenceBusy = true) }
            val refStats = runCatching { manager.imageStats(uri) }.getOrNull()
            val srcStats = withContext(Dispatchers.Default) { statsOf(source) }
            _state.update { it.copy(referenceBusy = false) }
            if (refStats == null || srcStats == null) {
                postMessage("参考图读取失败，请换一张 JPG / PNG")
                return@launch
            }
            val suggestion = ColorMatcher.suggest(srcStats, refStats)
            val current = _state.value.params
            val merged = current.adjustments.copy(
                exposure = suggestion.exposure,
                contrast = suggestion.contrast,
                temperature = suggestion.temperature,
                tint = suggestion.tint,
                saturation = suggestion.saturation
            )
            setParams(current.copy(adjustments = merged))
            if (ColorMatcher.isClose(srcStats, refStats)) {
                postMessage("两张图风格已经很接近，参数变化很小")
            } else {
                postMessage(
                    "追色完成：曝光 ${suggestion.exposure.roundToInt()} / 色温 ${suggestion.temperature.roundToInt()} / " +
                        "色调 ${suggestion.tint.roundToInt()} / 对比 ${suggestion.contrast.roundToInt()} / 饱和 ${suggestion.saturation.roundToInt()}"
                )
            }
        }
    }

    /** 统计当前预览图的色彩分布（采样，最多约 4 万像素） */
    private fun statsOf(bitmap: Bitmap): ColorMatcher.ImageStats? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val total = w * h
        val pixels = IntArray(total)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val step = maxOf(1, total / 40_000)
        return ColorMatcher.stats(pixels, total, step)
    }

    // ---------------------------------------------------------------- 快照 / 草稿

    /** 把当前参数保存为命名快照 */
    fun addSnapshot() {
        val params = _state.value.params
        val time = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date())
        val snap = Snapshot(name = "快照 $time", createdAt = System.currentTimeMillis(), params = params)
        val list = listOf(snap) + _state.value.snapshots
        applySnapshots(list)
        postMessage("已保存快照：${snap.name}")
    }

    /** 套用某个快照（作为一步可撤销操作） */
    fun applySnapshot(snapshot: Snapshot) {
        setParams(snapshot.params)
        postMessage("已套用：${snapshot.name}")
    }

    /** 删除快照 */
    fun deleteSnapshot(createdAt: Long) {
        applySnapshots(_state.value.snapshots.filterNot { it.createdAt == createdAt })
    }

    private fun applySnapshots(list: List<Snapshot>) {
        _state.update { it.copy(snapshots = list) }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { SnapshotStore.save(snapshotFile(), list) } }
        }
    }

    private fun snapshotFile(): File = File(getApplication<Application>().filesDir, "snapshots.json")

    private fun draftFile(): File = File(getApplication<Application>().filesDir, "draft.json")

    private suspend fun saveDraft(uri: Uri?, params: EditParams) {
        if (uri == null) return
        val file = draftFile()
        runCatching {
            withContext(Dispatchers.IO) {
                if (params == EditParams()) {
                    DraftStore.clear(file)
                } else {
                    DraftStore.save(file, Draft(uri.toString(), params, System.currentTimeMillis()))
                }
            }
        }
    }

    /** 恢复上次未完成的草稿 */
    fun restoreDraft() {
        val draft = pendingDraft
        pendingDraft = null
        _state.update { it.copy(draftAvailable = false) }
        if (draft == null) return
        loadImage(Uri.parse(draft.imageUri), presetParams = draft.params)
    }

    /** 放弃草稿 */
    fun discardDraft() {
        pendingDraft = null
        _state.update { it.copy(draftAvailable = false) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { DraftStore.clear(draftFile()) }
        }
    }

    // ---------------------------------------------------------------- 预设分享包

    /** 导出 zip 分享包：预设 JSON + 当前引用的 LUT 文件 */
    fun exportBundle(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val params = _state.value.params
                val lutFile = params.lutPath?.let { File(it) }?.takeIf { it.isFile && it.length() < 20L * 1024 * 1024 }
                val bytes = PresetPackage.pack(
                    params = params,
                    lutName = lutFile?.name,
                    lutBytes = lutFile?.readBytes()
                )
                withContext(Dispatchers.IO) {
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: throw IOException("无法写入文件")
                    out.use { it.write(bytes) }
                }
            }.onSuccess {
                postMessage("分享包已导出（含预设与 LUT）")
            }.onFailure {
                postMessage("导出分享包失败：${it.message}")
            }
        }
    }

    /** 导入 zip 分享包：还原预设，并把包里的 LUT 落盘后指向它 */
    fun importBundle(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    val input = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw IOException("无法读取文件")
                    input.use { it.readBytes() }
                }
                val unpacked = withContext(Dispatchers.IO) { PresetPackage.unpack(bytes) }
                val lutPath = if (unpacked.lutBytes != null && unpacked.lutName != null) {
                    withContext(Dispatchers.IO) {
                        manager.importLutBytes(unpacked.lutName, unpacked.lutBytes)
                    }
                } else {
                    unpacked.params.lutPath?.takeIf { File(it).isFile }
                }
                unpacked.params.copy(lutPath = lutPath)
            }.onSuccess { loaded ->
                setParams(loaded)
                postMessage(if (loaded.lutPath != null) "已导入分享包（含 LUT）" else "已导入分享包")
            }.onFailure {
                postMessage("导入分享包失败：${it.message}")
            }
        }
    }

    // ---------------------------------------------------------------- 崩溃日志

    /** 关掉崩溃日志弹窗并清除记录 */
    fun consumeCrashLog() {
        CrashReporter.clear(getApplication<Application>())
        _state.update { it.copy(crashLog = null) }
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

    /** 从默认预设文件恢复参数 */
    fun loadPreset() {
        viewModelScope.launch {
            val file = PresetStore.defaultFile(getApplication<Application>().filesDir)
            val loaded = withContext(Dispatchers.IO) { PresetStore.load(file) }
            if (loaded == null) {
                postMessage("还没有保存过预设")
            } else {
                setParams(loaded)
                postMessage("预设已载入")
            }
        }
    }

    /** 把当前参数导出成 JSON 文件（通过 SAF 写到用户选择的位置） */
    fun exportPreset(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: throw IOException("无法写入文件")
                    out.use { it.write(PresetStore.encode(_state.value.params).toByteArray(Charsets.UTF_8)) }
                }
            }.onSuccess {
                postMessage("预设已导出")
            }.onFailure {
                postMessage("预设导出失败：${it.message}")
            }
        }
    }

    /** 从用户选择的位置导入 JSON 预设 */
    fun importPreset(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val input = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw IOException("无法读取文件")
                    val text = input.use { it.readBytes().toString(Charsets.UTF_8) }
                    PresetStore.decode(text)
                }
            }.onSuccess { loaded ->
                setParams(loaded)
                postMessage("预设已导入")
            }.onFailure {
                postMessage("预设导入失败：${it.message}")
            }
        }
    }

    // ---------------------------------------------------------------- 导出

    /** 导出当前图片到系统相册 */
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
                    val note = when {
                        result.losslessCopy -> "（未做编辑，原图无损复制，未重新压缩）"
                        result.downscaled -> "（内存不足，已降采样保存）"
                        else -> ""
                    }
                    postMessage("已保存：Pictures/LUTDemo/${result.displayName}$note")
                }
                .onFailure { error ->
                    postMessage("导出失败：${error.message}")
                }
            _state.update { it.copy(isExporting = false) }
        }
    }

    /**
     * 批量导出：把当前参数依次套到多张图片上。
     *
     * 每张图独立读取 EXIF（保证 EXIF 水印与「保留 EXIF」逐张正确），
     * 进度写到 state 里供 UI 显示，可随时取消（当前这张处理完即停）。
     */
    fun exportBatch(
        uris: List<Uri>,
        format: ImageExporter.Format,
        quality: Int,
        keepExif: Boolean,
        paramsOverride: EditParams? = null
    ) {
        if (uris.isEmpty()) {
            postMessage("没有选择图片")
            return
        }
        batchJob?.cancel()
        val params = paramsOverride ?: _state.value.params
        val application = getApplication<Application>()
        batchJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    batchRunning = true,
                    isExporting = true,
                    batchTotal = uris.size,
                    batchDone = 0,
                    batchFailed = 0
                )
            }
            var success = 0
            var failed = 0
            try {
                for (uri in uris) {
                    ensureActive()
                    val imageExif = runCatching {
                        withContext(Dispatchers.IO) { com.example.lutdemo.core.ExifReader.read(application, uri) }
                    }.getOrNull()
                    val result = runCatching {
                        manager.export(uri, params, imageExif, format, quality, keepExif)
                    }
                    if (result.isSuccess) success++ else failed++
                    _state.update { it.copy(batchDone = success + failed, batchFailed = failed) }
                }
                postMessage(
                    "批量导出完成：成功 $success 张" + if (failed > 0) "，失败 $failed 张" else ""
                )
            } catch (e: CancellationException) {
                postMessage("已取消批量导出（已完成 $success 张）")
                throw e
            } finally {
                _state.update {
                    it.copy(
                        batchRunning = false,
                        isExporting = false,
                        batchTotal = 0,
                        batchDone = 0,
                        batchFailed = 0
                    )
                }
            }
        }
    }

    /** 取消批量导出（当前这张处理完后停止） */
    fun cancelBatch() {
        batchJob?.cancel()
        batchJob = null
    }

    // ---------------------------------------------------------------- 内部

    /** 用当前参数重算预览图；被取消时丢弃结果 */
    private suspend fun renderPreview(params: EditParams) {
        val source = previewSource ?: return
        val base = withContext(Dispatchers.Default) { ensureBase(source, params.geometry, params.healSpots) }
        val rendered = runCatching { manager.renderPreview(base, params, exif) }.getOrNull()
            ?: return
        currentCoroutineContext().ensureActive()
        val histogram = runCatching {
            withContext(Dispatchers.Default) { computeHistogram(rendered) }
        }.getOrNull()
        _state.update {
            it.copy(original = base, processed = rendered, histogram = histogram)
        }
    }

    /** 取得（并缓存）按修复点与几何参数处理后的底图 */
    private fun ensureBase(source: Bitmap, geometry: Geometry, healSpots: List<HealSpot>): Bitmap {
        val geo = geometry.normalized()
        val cached = baseBitmap
        if (cached != null && !cached.isRecycled && baseGeometry == geo &&
            baseHeal == healSpots && baseSource === source
        ) {
            return cached
        }
        var input = source
        var ownedInput = false
        if (healSpots.isNotEmpty()) {
            val copy = source.copy(Bitmap.Config.ARGB_8888, true)
            if (copy != null) {
                HealProcessor.apply(copy, healSpots)
                input = copy
                ownedInput = true
            }
        }
        val transformed = GeometryTransformer.transform(input, geo, requireMutable = false)
        if (ownedInput && transformed !== input && !input.isRecycled) input.recycle()
        if (cached != null && cached !== source && cached !== transformed && !cached.isRecycled) {
            cached.recycle()
        }
        baseBitmap = transformed
        baseGeometry = geo
        baseHeal = healSpots
        baseSource = source
        return transformed
    }

    /** 统计效果图直方图（采样，避免全图逐像素） */
    private fun computeHistogram(bitmap: Bitmap): HistogramData {
        val width = bitmap.width
        val height = bitmap.height
        val total = width * height
        if (total <= 0) return HistogramData(IntArray(256), IntArray(256), IntArray(256), IntArray(256), 1)
        if (histogramBuffer.size != total) histogramBuffer = IntArray(total)
        bitmap.getPixels(histogramBuffer, 0, width, 0, 0, width, height)
        val step = maxOf(1, total / 160_000)
        return Histogram.compute(histogramBuffer, total, step)
    }

    /** 一次性消息：UI 展示后调用 [consumeMessage] 清除 */
    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun postMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    companion object {
        private const val MAX_HISTORY = 60
    }
}
