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
import com.example.lutdemo.core.adjust.AutoTone
import com.example.lutdemo.core.adjust.ColorMatcher
import com.example.lutdemo.core.adjust.CurveMath
import com.example.lutdemo.core.adjust.HealProcessor
import com.example.lutdemo.core.adjust.WhiteBalancePicker
import com.example.lutdemo.core.ai.AiApply
import com.example.lutdemo.core.ai.AiBatchOptions
import com.example.lutdemo.core.ai.AiBatchPlanner
import com.example.lutdemo.core.ai.AiBatchReport
import com.example.lutdemo.core.ai.AiConfig
import com.example.lutdemo.core.ai.AiConfigStore
import com.example.lutdemo.core.ai.AiEngine
import com.example.lutdemo.core.ai.AiHistoryEntry
import com.example.lutdemo.core.ai.AiHistoryStore
import com.example.lutdemo.core.ai.AiImageEncoder
import com.example.lutdemo.core.ai.AiProvider
import com.example.lutdemo.core.ai.AiRequest
import com.example.lutdemo.core.ai.AiResult
import com.example.lutdemo.core.ai.SceneEnhancer
import com.example.lutdemo.core.ai.AiTask
import com.example.lutdemo.core.ai.AiVariant
import com.example.lutdemo.core.adjust.ScopeMode
import com.example.lutdemo.core.automation.EditRule
import com.example.lutdemo.core.automation.EditRules
import com.example.lutdemo.core.edit.EditHistory
import com.example.lutdemo.core.edit.EditStep
import com.example.lutdemo.core.export.CompareExporter
import com.example.lutdemo.core.export.ExportSettings
import com.example.lutdemo.core.export.BatchKind
import com.example.lutdemo.core.export.BatchRequest
import com.example.lutdemo.core.export.BatchRunner
import com.example.lutdemo.core.export.ExportService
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
import com.example.lutdemo.core.params.SplitTone
import com.example.lutdemo.core.params.SnapshotStore
import com.example.lutdemo.core.params.CurveChannel
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.Geometry
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.HslColor
import com.example.lutdemo.core.params.IDENTITY_CURVE_POINTS
import com.example.lutdemo.core.params.LayerMode
import com.example.lutdemo.core.params.LocalAdjustments
import com.example.lutdemo.core.params.MaskCombine
import com.example.lutdemo.core.params.MaskRange
import com.example.lutdemo.core.params.RangeKind
import com.example.lutdemo.core.params.SegmentClass
import com.example.lutdemo.core.params.LensCorrection
import com.example.lutdemo.core.params.OverlayConfig
import com.example.lutdemo.core.params.PresetPrefs
import com.example.lutdemo.core.params.PresetPrefsStore
import com.example.lutdemo.core.params.PresetStore
import com.example.lutdemo.core.params.RecentEdit
import com.example.lutdemo.core.params.RecentStore
import com.example.lutdemo.core.params.XmpPreset
import com.example.lutdemo.core.params.Recipe
import com.example.lutdemo.core.params.Recipes
import com.example.lutdemo.core.params.ToneCurve
import com.example.lutdemo.core.segment.OnDeviceSegmenter
import com.example.lutdemo.core.segment.TfliteSegmenter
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

    /** 配方强度：套用配方前的参数快照 + 当前配方（调强度时从快照重新混合） */
    private var recipeBase: EditParams? = null
    private var activeRecipe: Recipe? = null
    private var recipeLutPath: String? = null

    /** LUT 收藏 / 最近使用 */
    private var lutPrefs = PresetPrefs()

    /** AI 方案强度：套用前的参数快照 + 完整目标参数 */
    private var aiBase: EditParams? = null
    private var aiTarget: EditParams? = null

    /** 同一张图 + 同一请求的短期结果缓存（60 秒内不重复调用模型，省免费额度） */
    private var aiCacheKey: String = ""
    private var aiCachedResult: AiResult? = null
    private var aiCacheAt: Long = 0L

    /** 当前图片的文件名（命名模板 / 最近编辑用） */
    private var sourceName: String = ""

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
        // 前台服务进度 → 页面状态栏（与通知栏读同一份数据）
        viewModelScope.launch {
            BatchRunner.progress.collect { p ->
                _state.update {
                    it.copy(
                        batchRunning = p.running && p.kind == BatchKind.PLAIN,
                        aiBatchRunning = p.running && p.kind == BatchKind.AI,
                        batchTotal = p.total,
                        batchDone = p.done,
                        batchFailed = p.failed,
                        aiBatchTotal = p.total,
                        aiBatchDone = p.done,
                        aiBatchFailed = p.failed,
                        aiBatchExported = p.exported,
                        aiBatchOffline = p.offline,
                        aiBatchCurrent = p.current,
                        aiBatchModel = p.model,
                        isExporting = p.running
                    )
                }
                if (p.message != null) {
                    postMessage(p.message)
                    BatchRunner.consumeMessage()
                }
            }
        }
        // 自动化规则（本机 JSON，首次给两条可用示例）
        viewModelScope.launch(Dispatchers.IO) {
            val rules = com.example.lutdemo.core.automation.EditRulesStore.load(getApplication())
            _state.update { it.copy(rules = rules) }
        }
        // 上次崩溃日志（有的话弹窗展示）
        val app = getApplication<Application>()
        _state.update {
            it.copy(
                crashLog = CrashReporter.last(app),
                themeMode = com.example.lutdemo.ui.theme.ThemePrefs.load(app)
            )
        }
        // 命名快照与未完成草稿
        _state.update { it.copy(snapshots = SnapshotStore.load(snapshotFile())) }
        // LUT 收藏 / 最近使用 + 最近编辑记录
        lutPrefs = PresetPrefsStore.load(prefsFile())
        val aiConfig = AiConfigStore.load(app)
        _state.update {
            it.copy(
                favoriteLutIds = lutPrefs.favoriteLutIds.toSet(),
                recentLutIds = lutPrefs.recentLutIds,
                recentEdits = RecentStore.load(recentFile()),
                aiConfig = aiConfig,
                aiHistory = AiHistoryStore.load(app)
            )
        }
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
            recordStep(newParams, coalesce)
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

    /** 修改镜头校正参数（畸变 / 暗角补偿 / 色散） */
    fun updateLens(block: (LensCorrection) -> LensCorrection) {
        val current = _state.value.params
        setParams(current.copy(lens = block(current.lens)))
    }

    /** 修改叠加图层参数 */
    fun updateOverlay(block: (OverlayConfig) -> OverlayConfig) {
        val current = _state.value.params
        setParams(current.copy(overlay = block(current.overlay)))
    }

    /** 导入叠加素材（双重曝光 / 纹理叠加） */
    fun importOverlay(uri: Uri) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { manager.importAsset(uri, "overlays", "overlay.jpg") } }
                .onSuccess { path ->
                    val current = _state.value.params
                    val opacity = if (current.overlay.opacity <= 0f) 60f else current.overlay.opacity
                    setParams(current.copy(overlay = current.overlay.copy(imagePath = path, opacity = opacity)))
                    postMessage("已导入叠加图层：可调混合模式与不透明度")
                }
                .onFailure { postMessage("叠加图导入失败：${it.message}") }
        }
    }

    /** 移除叠加图层 */
    fun clearOverlay() {
        val current = _state.value.params
        if (current.overlay == OverlayConfig()) return
        setParams(current.copy(overlay = OverlayConfig()))
    }

    /** 导入水印 logo 图片 */
    fun importWatermarkLogo(uri: Uri) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { manager.importAsset(uri, "watermarks", "logo.png") } }
                .onSuccess { path ->
                    val current = _state.value.params
                    setParams(current.copy(watermark = current.watermark.copy(imagePath = path)))
                    postMessage("已导入水印 logo")
                }
                .onFailure { postMessage("logo 导入失败：${it.message}") }
        }
    }

    /** 移除水印 logo */
    fun clearWatermarkLogo() {
        val current = _state.value.params
        if (current.watermark.imagePath == null) return
        setParams(current.copy(watermark = current.watermark.copy(imagePath = null)))
    }

    /** 复制当前调色参数（LUT / 光效 / 曲线 / 混色 / 分级 / 细节 / 胶片），可粘贴到另一张图 */
    fun copyColorParams() {
        val p = _state.value.params
        val copy = EditParams(
            lutPath = p.lutPath,
            lutStrength = p.lutStrength,
            adjustments = p.adjustments,
            toneCurve = p.toneCurve,
            hsl = p.hsl,
            colorGrading = p.colorGrading,
            detail = p.detail,
            film = p.film
        )
        _state.update { it.copy(copiedParams = copy) }
        postMessage("已复制调色参数，换图后可「粘贴参数」")
    }

    /** 粘贴已复制的调色参数（保留当前图的构图 / 水印 / 局部蒙版 / 修复 / 镜头 / 叠加） */
    fun pasteColorParams() {
        val copied = _state.value.copiedParams
        if (copied == null) {
            postMessage("还没有复制过参数")
            return
        }
        val current = _state.value.params
        setParams(
            current.copy(
                lutPath = copied.lutPath,
                lutStrength = copied.lutStrength,
                adjustments = copied.adjustments,
                toneCurve = copied.toneCurve,
                hsl = copied.hsl,
                colorGrading = copied.colorGrading,
                detail = copied.detail,
                film = copied.film
            )
        )
        postMessage("已粘贴调色参数")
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
    fun applyLut(path: String, id: String? = null) {
        setParams(_state.value.params.copy(lutPath = path, lutStrength = 1f))
        if (id != null) recordLutUse(id)
    }

    /** 收藏 / 取消收藏某个内置 LUT */
    fun toggleLutFavorite(id: String) {
        lutPrefs = lutPrefs.toggleFavorite(id)
        _state.update { it.copy(favoriteLutIds = lutPrefs.favoriteLutIds.toSet()) }
        persistLutPrefs()
    }

    /** 记一次 LUT 最近使用（按最近使用排序用） */
    private fun recordLutUse(id: String) {
        lutPrefs = lutPrefs.touchRecent(id)
        _state.update { it.copy(recentLutIds = lutPrefs.recentLutIds) }
        persistLutPrefs()
    }

    private fun persistLutPrefs() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { PresetPrefsStore.save(prefsFile(), lutPrefs) } }
        }
    }

    private fun prefsFile(): File = File(getApplication<Application>().filesDir, "preset_prefs.json")

    private fun recentFile(): File = File(getApplication<Application>().filesDir, "recent.json")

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
                    sourceName = manager.displayNameOf(uri) ?: uri.lastPathSegment ?: "图片"
                    recordRecent(uri, sourceName, _state.value.params)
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
        recipeBase = current
        activeRecipe = recipe
        recipeLutPath = lutPath
        pushHistoryAndSet(applied)
        _state.update { it.copy(recipeStrength = 1f, activeRecipeName = recipe.name) }
        recipe.lutId?.let { id -> recordLutUse(id) }
        postMessage("已应用配方：${recipe.name}（可在下方调配方强度）")
    }

    /**
     * 调整当前配方的强度 0..1：从应用配方前的参数出发，对颜色类参数做线性插值；
     * 强度 0 等于回到套用前，1 等于完整配方。构图 / 水印 / 局部蒙版 / 修复保持不变。
     */
    fun setRecipeStrength(strength: Float) {
        val base = recipeBase
        val recipe = activeRecipe
        if (base == null || recipe == null) return
        val t = strength.coerceIn(0f, 1f)
        val current = _state.value.params
        val target = recipe.params
        val blended = blendRecipe(base, target, t, recipeLutPath)
        // 保留「应用配方后」用户可能改过的水印 / 构图等非颜色项
        val merged = blended.copy(
            watermark = current.watermark,
            geometry = current.geometry,
            frame = current.frame,
            healSpots = current.healSpots,
            localMasks = current.localMasks,
            lens = current.lens,
            overlay = current.overlay
        )
        _state.update { it.copy(params = merged, recipeStrength = t) }
    }

    private fun blendRecipe(base: EditParams, recipe: EditParams, t: Float, lutPath: String?): EditParams {
        val ba = base.adjustments
        val ra = recipe.adjustments
        fun l(a: Float, b: Float): Float = a + (b - a) * t
        val adj = Adjustments(
            brightness = l(ba.brightness, ra.brightness),
            exposure = l(ba.exposure, ra.exposure),
            contrast = l(ba.contrast, ra.contrast),
            highlights = l(ba.highlights, ra.highlights),
            shadows = l(ba.shadows, ra.shadows),
            whites = l(ba.whites, ra.whites),
            blacks = l(ba.blacks, ra.blacks),
            temperature = l(ba.temperature, ra.temperature),
            tint = l(ba.tint, ra.tint),
            vibrance = l(ba.vibrance, ra.vibrance),
            saturation = l(ba.saturation, ra.saturation),
            vignette = l(ba.vignette, ra.vignette),
            grain = l(ba.grain, ra.grain),
            grainSize = l(ba.grainSize, ra.grainSize)
        )
        val detail = DetailAdjustments(
            sharpen = l(base.detail.sharpen, recipe.detail.sharpen),
            clarity = l(base.detail.clarity, recipe.detail.clarity),
            dehaze = l(base.detail.dehaze, recipe.detail.dehaze),
            denoise = l(base.detail.denoise, recipe.detail.denoise),
            texture = l(base.detail.texture, recipe.detail.texture)
        )
        val film = FilmEffects(
            glow = l(base.film.glow, recipe.film.glow),
            lightLeak = l(base.film.lightLeak, recipe.film.lightLeak),
            softFocus = l(base.film.softFocus, recipe.film.softFocus),
            chroma = l(base.film.chroma, recipe.film.chroma)
        )
        val hsl = HslAdjustments().withBand(HslColor.RED, blendBand(base.hsl.red, recipe.hsl.red, t))
            .withBand(HslColor.ORANGE, blendBand(base.hsl.orange, recipe.hsl.orange, t))
            .withBand(HslColor.YELLOW, blendBand(base.hsl.yellow, recipe.hsl.yellow, t))
            .withBand(HslColor.GREEN, blendBand(base.hsl.green, recipe.hsl.green, t))
            .withBand(HslColor.AQUA, blendBand(base.hsl.aqua, recipe.hsl.aqua, t))
            .withBand(HslColor.BLUE, blendBand(base.hsl.blue, recipe.hsl.blue, t))
            .withBand(HslColor.PURPLE, blendBand(base.hsl.purple, recipe.hsl.purple, t))
            .withBand(HslColor.MAGENTA, blendBand(base.hsl.magenta, recipe.hsl.magenta, t))
        val grading = ColorGrading(
            shadows = blendTone(base.colorGrading.shadows, recipe.colorGrading.shadows, t),
            midtones = blendTone(base.colorGrading.midtones, recipe.colorGrading.midtones, t),
            highlights = blendTone(base.colorGrading.highlights, recipe.colorGrading.highlights, t),
            balance = l(base.colorGrading.balance, recipe.colorGrading.balance)
        )
        val curve = blendCurve(base.toneCurve, recipe.toneCurve, t)
        val lutStrength = when {
            recipe.lutPath != null || lutPath != null -> base.lutStrength + (recipe.lutStrength - base.lutStrength) * t
            else -> base.lutStrength
        }
        return base.copy(
            lutPath = if (recipe.lutStrength > 0f || recipe.lutPath != null) {
                lutPath ?: base.lutPath
            } else base.lutPath,
            lutStrength = lutStrength,
            adjustments = adj,
            toneCurve = curve,
            hsl = hsl,
            colorGrading = grading,
            detail = detail,
            film = film
        )
    }

    private fun blendBand(a: HslBand, b: HslBand, t: Float): HslBand = HslBand(
        hue = a.hue + (b.hue - a.hue) * t,
        saturation = a.saturation + (b.saturation - a.saturation) * t,
        luminance = a.luminance + (b.luminance - a.luminance) * t
    )

    private fun blendTone(a: SplitTone, b: SplitTone, t: Float): SplitTone =
        if (b.saturation <= 0f) a
        else SplitTone(
            hue = if (a.saturation <= 0f) b.hue else a.hue + (b.hue - a.hue) * t,
            saturation = a.saturation + (b.saturation - a.saturation) * t
        )

    private fun blendCurve(a: ToneCurve, b: ToneCurve, t: Float): ToneCurve {
        if (t >= 0.999f) return b
        if (t <= 0.001f) return a
        fun mix(pa: List<CurvePoint>, pb: List<CurvePoint>): List<CurvePoint> {
            val ta = CurveMath.table(pa)
            val tb = CurveMath.table(pb)
            val points = ArrayList<CurvePoint>(8)
            for (i in 0..7) {
                val x = i / 7f
                val idx = (x * 255f).roundToInt().coerceIn(0, 255)
                val ya = ta[idx]
                val yb = tb[idx]
                points += CurvePoint(x, (ya + (yb - ya) * t).coerceIn(0f, 1f))
            }
            return ToneCurve.sanitize(points)
        }
        return ToneCurve(
            master = mix(a.master, b.master),
            red = mix(a.red, b.red),
            green = mix(a.green, b.green),
            blue = mix(a.blue, b.blue)
        )
    }

    /** 把一次参数变化记为历史并直接写入（配方走这里，不受 450ms 合并影响） */
    private fun pushHistoryAndSet(params: EditParams) {
        val current = _state.value.params
        undoStack.addLast(current)
        while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        redoStack.clear()
        lastHistoryAt = 0L
        _state.update { it.copy(params = params, canUndo = true, canRedo = false) }
    }

    // ---------------------------------------------------------------- 自动校色 / 自动拉直    // ---------------------------------------------------------------- 自动校色 / 自动拉直

    /**
     * 自动校色：采样统计当前原图，自动给出曝光 / 对比 / 高光 / 阴影 / 白黑色阶 / 色温 / 色调。
     * 纯本机直方图统计（不联网、不用模型），可撤销、可继续微调。
     */
    fun autoTone() {
        val source = previewSource
        if (source == null) {
            postMessage("请先选择一张图片")
            return
        }
        viewModelScope.launch {
            val suggestion = runCatching { manager.autoTone(source) }.getOrNull()
            if (suggestion == null) {
                postMessage("自动校色失败")
                return@launch
            }
            if (AutoTone.isSmall(suggestion)) {
                postMessage("画面已经很均衡，自动校色变化很小")
                return@launch
            }
            val current = _state.value.params
            val merged = current.adjustments.copy(
                exposure = suggestion.exposure,
                contrast = suggestion.contrast,
                highlights = suggestion.highlights,
                shadows = suggestion.shadows,
                whites = suggestion.whites,
                blacks = suggestion.blacks,
                temperature = suggestion.temperature,
                tint = suggestion.tint
            )
            setParams(current.copy(adjustments = merged))
            postMessage(
                "自动校色：曝光 " + String.format(Locale.US, "%+.2f", suggestion.exposure / 50f) + "EV" +
                    " · 对比 " + suggestion.contrast.roundToInt() +
                    " · 色温 " + suggestion.temperature.roundToInt() +
                    " · 色调 " + suggestion.tint.roundToInt()
            )
        }
    }

    /** 自动拉直：统计画面中近水平边缘的倾角，自动写入拉直角度 */
    fun autoStraighten() {
        val source = previewSource
        if (source == null) {
            postMessage("请先选择一张图片")
            return
        }
        viewModelScope.launch {
            val result = runCatching { manager.autoStraighten(source) }.getOrNull() ?: return@launch
            if (result.confidence < 0.15f || kotlin.math.abs(result.straighten) < 0.3f) {
                postMessage("没有检测到明显的倾斜（置信度 ${(result.confidence * 100).roundToInt()}%）")
                return@launch
            }
            updateGeometry { it.copy(straighten = result.straighten.coerceIn(-45f, 45f)) }
            postMessage("自动拉直：${String.format(Locale.US, "%+.1f", result.straighten)}°（置信度 ${(result.confidence * 100).roundToInt()}%）")
        }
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

    // ---------------------------------------------------------------- AI 修图（AI 2.0）

    /** 切换工具分页 */
    fun setTool(tool: EditorTool) {
        _state.update { it.copy(activeTool = tool) }
    }

    /** 顶部「AI 修图」：跳到 AI 分页；Gemini 且未配 Key 时顺带弹设置 */
    fun openAiPanel() {
        setTool(EditorTool.AI)
        val config = _state.value.aiConfig
        if (config.provider == AiProvider.GEMINI && !config.hasKey) {
            _state.update { it.copy(showAiSettings = true) }
        }
    }

    fun setAiTask(task: AiTask) {
        _state.update { it.copy(aiTask = task) }
    }

    fun setAiInstruction(text: String) {
        _state.update { it.copy(aiInstruction = text.take(200)) }
    }

    fun showAiSettings() {
        _state.update { it.copy(showAiSettings = true) }
    }

    fun dismissAiSettings() {
        _state.update { it.copy(showAiSettings = false) }
    }

    fun saveAiSettings(config: AiConfig) {
        AiConfigStore.save(getApplication(), config)
        aiCacheKey = ""
        _state.update { it.copy(aiConfig = config, showAiSettings = false) }
        postMessage("AI 设置已保存到本机（Key 不随预设导出）")
    }

    fun clearAiKey() {
        AiConfigStore.clear(getApplication())
        aiCacheKey = ""
        _state.update { it.copy(aiConfig = AiConfig(), showAiSettings = false) }
        postMessage("已清除 AI Key 与端点配置")
    }

    fun clearAiHistory() {
        AiHistoryStore.clear(getApplication())
        _state.update { it.copy(aiHistory = emptyList()) }
        postMessage("AI 历史已清空")
    }

    /** 一键自动修图（旧入口保留，AI 面板内也能点） */
    fun onAiRetouch() = runAi(AiTask.AUTO, "", autoApply = true)

    /** 点快捷 chip：按指令修图并直接套用第一套方案 */
    fun runQuickInstruction(text: String) {
        _state.update { it.copy(aiTask = AiTask.INSTRUCTION, aiInstruction = text) }
        runAi(AiTask.INSTRUCTION, text, autoApply = true)
    }

    /**
     * 跑一次 AI 分析。
     *
     * 云端可用 → 只上传 1024px 预览，模型回参数 JSON；
     * 没配 Key / 网络失败 → 自动降级到离线统计顾问，功能不空白；
     * 同一张图 + 同一请求 60 秒内复用缓存，不浪费免费额度。
     */
    fun runAi(
        task: AiTask = _state.value.aiTask,
        instruction: String = _state.value.aiInstruction,
        autoApply: Boolean = task != AiTask.STYLES && task != AiTask.CRITIQUE
    ) {
        val source = previewSource
        if (source == null) {
            postMessage("请先选择一张图片")
            return
        }
        val config = _state.value.aiConfig
        val current = _state.value.params
        val cacheKey = listOf(
            sourceUri?.toString().orEmpty(), task.name, instruction.trim(),
            config.provider.name, config.model, config.baseUrl, config.sendImage.toString(),
            current.hashCode().toString()
        ).joinToString("|")
        val cached = aiCachedResult
        if (cached != null && cacheKey == aiCacheKey &&
            SystemClock.elapsedRealtime() - aiCacheAt < 60_000L
        ) {
            onAiResult(cached, instruction, autoApply, fromCache = true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(aiLoading = true) }
            val result = withContext(Dispatchers.IO) {
                val stats = AiImageEncoder.stats(source)
                val needsCloudConfig = (config.provider == AiProvider.GEMINI && !config.hasKey) ||
                    (config.provider == AiProvider.OPENAI_COMPATIBLE && config.baseUrl.isBlank())
                if (needsCloudConfig) {
                    AiEngine.fallback(stats, "未配置 Key / 端点，已使用离线顾问")
                } else {
                    runCatching {
                        // 纯文本模型（sendImage=false）不上传图，改发统计摘要
                        val base64 = if (config.sendImage) AiImageEncoder.encodePreview(source) else null
                        val request = AiRequest(
                            task = task,
                            instruction = instruction,
                            config = config,
                            lutChoices = AiEngine.lutChoices(
                                builtInLuts.map { it.preset.id to "${it.preset.name}：${it.preset.subtitle}" }
                            ),
                            currentSummary = AiEngine.currentSummary(current),
                            statsSummary = if (config.sendImage) "" else stats.summary()
                        )
                        AiEngine.analyze(request, base64)
                    }.getOrElse { error ->
                        AiEngine.fallback(stats, error.message ?: "未知错误")
                    }
                }
            }
            aiCacheKey = cacheKey
            aiCachedResult = result
            aiCacheAt = SystemClock.elapsedRealtime()
            onAiResult(result, instruction, autoApply, fromCache = false)
        }
    }

    private fun onAiResult(
        result: AiResult,
        instruction: String,
        autoApply: Boolean,
        fromCache: Boolean
    ) {
        var history = _state.value.aiHistory
        if (result.variants.isNotEmpty()) {
            val now = System.currentTimeMillis()
            for (entry in AiHistoryStore.fromResult(result, instruction, now * 10, now)) {
                history = AiHistoryStore.add(getApplication(), entry)
            }
        }
        _state.update {
            it.copy(
                aiLoading = false,
                aiVariants = result.variants,
                aiCritique = result.critique,
                aiModel = result.model,
                aiOffline = result.offline,
                aiHistory = history,
                aiSummary = if (result.offline) "离线顾问：${result.variants.firstOrNull()?.scene.orEmpty()}" else null
            )
        }
        if (autoApply && result.variants.isNotEmpty()) {
            applyAiVariant(result.variants.first(), notify = false)
        }
        postMessage(
            when {
                fromCache -> "复用刚才的 AI 建议（60 秒内不重复请求）"
                result.offline -> "云端不可用，已用离线顾问给出建议"
                result.task == AiTask.CRITIQUE -> "点评完成（${result.model}）"
                else -> "AI 分析完成（${result.model}），${result.variants.size} 套方案"
            }
        )
    }

    /** 应用一套方案：走统一撤销栈，可一键撤销、可调强度 */
    fun applyAiVariant(variant: AiVariant, notify: Boolean = true) {
        val base = _state.value.params
        val path = builtInLuts.firstOrNull { it.preset.id == variant.lutId }?.path
        val outcome = AiApply.build(variant, base, path, nextMaskId)
        nextMaskId = outcome.nextMaskId
        aiBase = base
        aiTarget = outcome.params
        pushHistoryAndSet(outcome.params)
        _state.update {
            it.copy(aiStrength = 1f, aiApplied = true, aiSummary = "${variant.name}｜${variant.summary}")
        }
        if (notify) postMessage("已应用 AI 方案「${variant.name}」（可撤销）")
    }

    /** 重放历史里的某套方案 */
    fun applyAiHistory(entry: AiHistoryEntry) {
        _state.update { it.copy(aiTask = entry.task, aiInstruction = entry.instruction) }
        applyAiVariant(entry.variant)
    }

    /** 调整已应用 AI 方案的强度 0..1（0 = 回到套用前） */
    fun setAiStrength(value: Float) {
        val base = aiBase ?: return
        val target = aiTarget ?: return
        val t = value.coerceIn(0f, 1f)
        setParams(AiApply.blend(base, target, t), recordHistory = false)
        _state.update { it.copy(aiStrength = t) }
    }

    // ---------------------------------------------------------------- 工作流：步骤历史 / 工程 / 规则 / 分割

    private var pendingStepLabel = "调整"

    /** 给下一步打标签（配方 / AI / 智能蒙版等入口调用） */
    fun markStep(label: String) { pendingStepLabel = label }

    private fun recordStep(params: EditParams, coalesce: Boolean) {
        val label = pendingStepLabel
        pendingStepLabel = "调整"
        _state.update { state ->
            if (coalesce && state.editSteps.isNotEmpty()) {
                val steps = state.editSteps.toMutableList()
                val i = state.editCursor.coerceIn(0, steps.size - 1)
                steps[i] = steps[i].copy(params = params)
                state.copy(editSteps = steps)
            } else {
                val (steps, cursor) = EditHistory.record(
                    state.editSteps, state.editCursor,
                    EditStep(label, params, System.currentTimeMillis())
                )
                state.copy(editSteps = steps, editCursor = cursor)
            }
        }
    }

    /** 跳到任意编辑步骤（不删除后续步骤，可随时前进回来） */
    fun jumpToStep(index: Int) {
        val state = _state.value
        val step = EditHistory.current(state.editSteps, index) ?: return
        val cursor = EditHistory.jump(state.editSteps, index)
        setParams(step.params, recordHistory = false)
        _state.update { it.copy(editCursor = cursor) }
        postMessage("已回到步骤「${step.label}」")
    }

    /** 导出可重放工程（.json） */
    fun exportProject(uri: Uri) {
        val state = _state.value
        val text = EditHistory.encode(
            EditHistory.projectOf(
                state.editSteps, state.editCursor,
                state.imageUri?.toString().orEmpty(), sourceName
            )
        )
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                    it.write(text.toByteArray(Charsets.UTF_8))
                } ?: error("无法写入文件")
            }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                postMessage(if (result.isSuccess) "工程已导出（${state.editSteps.size} 个步骤）" else "工程导出失败：${result.exceptionOrNull()?.message}")
            }
        }
    }

    /** 导入工程：恢复完整步骤链与当前参数（原图请自行重新选择） */
    fun importProject(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                } ?: error("无法读取文件")
            }.getOrElse {
                postMessage("工程导入失败：${it.message}")
                return@launch
            }
            val project = EditHistory.decode(text).getOrElse {
                postMessage("工程文件损坏：${it.message}")
                return@launch
            }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                _state.update {
                    it.copy(editSteps = project.steps, editCursor = project.cursor)
                }
                EditHistory.current(project.steps, project.cursor)?.let {
                    setParams(it.params, recordHistory = false)
                }
                postMessage("工程已导入：${project.steps.size} 个步骤${if (project.sourceName.isNotBlank()) "（原图 ${project.sourceName}）" else ""}")
            }
        }
    }

    fun setRulesEnabled(value: Boolean) {
        _state.update { it.copy(rulesEnabled = value) }
    }

    fun addRule(rule: EditRule) {
        val rules = _state.value.rules + rule
        _state.update { it.copy(rules = rules) }
        persistRules(rules)
    }

    fun toggleRule(id: Long) {
        val rules = _state.value.rules.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
        _state.update { it.copy(rules = rules) }
        persistRules(rules)
    }

    fun deleteRule(id: Long) {
        val rules = _state.value.rules.filter { it.id != id }
        _state.update { it.copy(rules = rules) }
        persistRules(rules)
    }

    fun importRules(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull()
            val rules = text?.let { EditRules.decode(it) }.orEmpty()
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                _state.update { it.copy(rules = rules) }
                persistRules(rules)
                postMessage("已导入 ${rules.size} 条规则")
            }
        }
    }

    fun exportRules(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = EditRules.encode(_state.value.rules)
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                    it.write(text.toByteArray(Charsets.UTF_8))
                }
            }
            postMessage("规则已导出")
        }
    }

    private fun persistRules(rules: List<EditRule>) {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.lutdemo.core.automation.EditRulesStore.save(getApplication(), rules)
        }
    }

    fun setScopeMode(mode: ScopeMode) { _state.update { it.copy(scopeMode = mode) } }
    fun setGpuEnabled(value: Boolean) { _state.update { it.copy(gpuEnabled = value) } }
    fun setWideGamut(value: Boolean) { _state.update { it.copy(wideGamut = value) } }
    fun setSoftProof(value: Boolean) { _state.update { it.copy(softProof = value) } }
    fun setCopyright(text: String) { _state.update { it.copy(copyright = text.take(200)) } }

    /** 循环切换主题：跟随系统 → 浅色 → 深色 → 跟随系统，并持久化 */
    fun cycleThemeMode() {
        val next = when (_state.value.themeMode) {
            com.example.lutdemo.ui.theme.ThemeMode.SYSTEM -> com.example.lutdemo.ui.theme.ThemeMode.LIGHT
            com.example.lutdemo.ui.theme.ThemeMode.LIGHT -> com.example.lutdemo.ui.theme.ThemeMode.DARK
            com.example.lutdemo.ui.theme.ThemeMode.DARK -> com.example.lutdemo.ui.theme.ThemeMode.SYSTEM
        }
        com.example.lutdemo.ui.theme.ThemePrefs.save(getApplication(), next)
        _state.update { it.copy(themeMode = next) }
        postMessage("主题：${next.label}")
    }

    /** 一键智能蒙版：端侧模型 / 启发式生成权重 PNG，再挂到范围蒙版管线上 */
    fun createSegmentMask(target: SegmentClass) {
        val source = previewSource
        if (source == null) {
            postMessage("请先选择一张图片")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(segmentStatus = "端侧分割中…") }
            val outcome = withContext(Dispatchers.IO) {
                val engine = TfliteSegmenter(getApplication())
                try {
                    OnDeviceSegmenter.generate(getApplication(), source, target, engine)
                } finally { engine.close() }
            }
            val path = if (target == SegmentClass.BACKGROUND) {
                OnDeviceSegmenter.invert(outcome.path, getApplication())
            } else outcome.path
            val adjustments = when (target) {
                SegmentClass.PERSON -> LocalAdjustments(exposure = 12f, temperature = 3f)
                SegmentClass.SKY -> LocalAdjustments(exposure = -8f, saturation = 12f)
                SegmentClass.FOREGROUND -> LocalAdjustments(exposure = 8f)
                SegmentClass.BACKGROUND -> LocalAdjustments(exposure = -8f, saturation = -6f)
            }
            markStep("智能蒙版·${target.label}")
            val mask = LocalMask(
                id = nextMaskId++,
                type = MaskType.LINEAR,
                name = "AI ${target.label}",
                range = MaskRange(
                    kind = RangeKind.SEGMENT,
                    segment = target,
                    segmentPath = path
                ),
                adjustments = adjustments
            )
            setParams(_state.value.params.copy(localMasks = _state.value.params.localMasks + mask))
            _state.update {
                it.copy(
                    segmentStatus = "${target.label}蒙版已生成 · ${outcome.method} · 置信度 ${(outcome.confidence * 100).toInt()}%"
                )
            }
            postMessage("已添加「AI ${target.label}」蒙版，可在「局部」里调参数 / 密度 / 组合方式")
        }
    }

    /** 端侧场景增强：按画面统计给 2~3 套分区方案，自动应用第一套（可撤销、可调 AI 强度） */
    fun enhanceScene() {
        val source = previewSource ?: run { postMessage("请先选择一张图片"); return }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SceneEnhancer.suggest(AiImageEncoder.stats(source))
            }
            _state.update {
                it.copy(
                    aiTask = AiTask.STYLES,
                    aiVariants = result.variants,
                    aiCritique = result.critique,
                    aiModel = "on-device",
                    aiOffline = true,
                    aiSummary = "端侧场景增强：${result.variants.size} 套方案"
                )
            }
            markStep("场景增强")
            applyAiVariant(result.variants.first(), notify = false)
            postMessage("端侧场景增强：${result.variants.first().name}（可撤销 / 可调强度）")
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

    /** 添加颜色 / 亮度范围蒙版：按像素属性选取区域，几何参数不参与 */
    fun addRangeMask(kind: RangeKind) {
        val current = _state.value.params
        val name = if (kind == RangeKind.COLOR) "颜色范围" else "亮度范围"
        val mask = LocalMask(
            id = nextMaskId++,
            type = MaskType.LINEAR,
            name = "$name ${current.localMasks.size + 1}",
            range = MaskRange(kind = kind, hue = 210f, hueTolerance = 45f),
            adjustments = LocalAdjustments(exposure = 18f, saturation = 8f)
        )
        setParams(current.copy(localMasks = current.localMasks + mask))
        _state.update { it.copy(selectedMaskId = mask.id, maskTapActive = false) }
        postMessage("已添加「${mask.name}」：用色相 / 亮度滑杆选取区域")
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

    /** 调整画笔硬度 0.1..1（内部满强度半径占比） */
    fun setBrushHardness(hardness: Float) {
        _state.update { it.copy(brushHardness = hardness.coerceIn(0.1f, 1f)) }
    }

    /** 调整画笔流量 0.05..1（新落笔的强度） */
    fun setBrushFlow(flow: Float) {
        _state.update { it.copy(brushFlow = flow.coerceIn(0.05f, 1f)) }
    }

    /** 切换画笔擦除模式（落笔写进 eraseStamps，从已画区域里减去） */
    fun toggleMaskErase() {
        _state.update { it.copy(maskEraseMode = !it.maskEraseMode) }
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
                val stamp = BrushStamp(
                    u = u, v = v,
                    radius = state.brushRadius,
                    strength = state.brushFlow,
                    hardness = state.brushHardness
                )
                if (state.maskEraseMode) {
                    updateMask(id) { it.copy(eraseStamps = it.eraseStamps + stamp) }
                } else {
                    updateMask(id) { it.copy(stamps = it.stamps + stamp) }
                }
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

    /** 导出当前图片到系统相册（带完整导出选项：格式 / 尺寸 / 命名 / 目录 / EXIF / GPS） */
    /** 把工作流面板里的广色域 / 版权开关合进导出设置 */
    private fun withColorSettings(settings: ExportSettings): ExportSettings {
        val state = _state.value
        val wide = state.wideGamut && !state.softProof
        return settings.copy(
            embedIcc = settings.embedIcc || wide,
            colorSpace = if (wide && settings.colorSpace == "sRGB") "Display P3" else settings.colorSpace,
            copyright = settings.copyright.ifBlank { state.copyright }
        )
    }

    fun export(settings: ExportSettings) {
        val uri = sourceUri
        if (uri == null) {
            postMessage("请先选择一张图片")
            return
        }
        val params = _state.value.params
        val exifInfo = exif
        viewModelScope.launch {
            _state.update { it.copy(isExporting = true) }
            runCatching {
                val s = withColorSettings(settings)
                manager.export(uri, params, exifInfo, s.format, s.quality, s.keepExif, s)
            }
                .onSuccess { result ->
                    val note = buildString {
                        if (result.losslessCopy) append("（未做编辑，原图无损复制，未重新压缩）")
                        else if (result.downscaled) append("（内存不足，已降采样保存）")
                        else if (result.resized) append("（已按设置缩小长边）")
                        if (result.encoder.isNotEmpty()) append(" · ").append(result.encoder)
                    }
                    postMessage("已保存：${result.relativePath}/${result.displayName}$note")
                }
                .onFailure { error ->
                    postMessage("导出失败：${error.message}")
                }
            _state.update { it.copy(isExporting = false) }
        }
    }

    /** 提交批量导出到前台服务：离开页面 / Activity 被销毁后仍继续，进度见通知栏与页面状态栏 */
    fun exportBatch(
        uris: List<Uri>,
        settings: ExportSettings,
        paramsOverride: EditParams? = null
    ) {
        if (uris.isEmpty()) {
            postMessage("没有选择图片")
            return
        }
        ExportService.start(
            getApplication(),
            BatchRequest(
                kind = BatchKind.PLAIN,
                uris = uris,
                settings = withColorSettings(settings),
                params = paramsOverride ?: _state.value.params,
                rules = _state.value.rules,
                rulesEnabled = _state.value.rulesEnabled,
                lutPaths = builtInLuts.associate { it.preset.id to it.path }
            )
        )
    }

    /** 保存批量 AI 修图选项（下次打开对话框回填） */
    fun setAiBatchOptions(options: AiBatchOptions) {
        _state.update { it.copy(aiBatchOptions = options) }
    }

    /**
     * 批量 AI 修图：每张图独立分析、独立参数、独立导出，执行体在前台服务里。
     * 云端只收 1024px 压缩预览；失败 / 未配置自动降级离线顾问。
     */
    fun exportBatchAi(
        uris: List<Uri>,
        settings: ExportSettings,
        options: AiBatchOptions = _state.value.aiBatchOptions
    ) {
        if (uris.isEmpty()) {
            postMessage("没有选择图片")
            return
        }
        setAiBatchOptions(options)
        ExportService.start(
            getApplication(),
            BatchRequest(
                kind = BatchKind.AI,
                uris = uris,
                settings = withColorSettings(settings),
                params = _state.value.params,
                aiOptions = options,
                aiConfig = _state.value.aiConfig,
                lutChoices = AiEngine.lutChoices(
                    builtInLuts.map { it.preset.id to "${it.preset.name}：${it.preset.subtitle}" }
                ),
                rules = _state.value.rules,
                rulesEnabled = _state.value.rulesEnabled,
                lutPaths = builtInLuts.associate { it.preset.id to it.path }
            )
        )
    }

    /** 取消当前批量任务（当前张处理完即停） */
    fun cancelBatch() {
        BatchRunner.cancel()
    }

    // ---------------------------------------------------------------- 对比拼图 / 导出 LUT / XMP / 最近编辑

    /** 导出前后对比拼图（原图 + 效果图横向 / 纵向拼接）到相册 */
    fun exportCompare(layout: CompareExporter.Layout) {
        val before = _state.value.sourcePreview
        val after = _state.value.processed
        if (before == null || after == null) {
            postMessage("请先选择图片并等待预览完成")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isExporting = true) }
            runCatching { manager.exportCompare(before, after, exif, layout) }
                .onSuccess { postMessage("对比拼图已保存：${it.relativePath}/${it.displayName}") }
                .onFailure { postMessage("对比拼图导出失败：${it.message}") }
            _state.update { it.copy(isExporting = false) }
        }
    }

    /** 把当前调色配方导出成 3D LUT（.cube，33³，只含颜色效果） */
    fun exportCube(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val title = "LUTdemo_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    manager.exportCube(uri, _state.value.params, title)
                }
            }.onSuccess {
                postMessage("已导出 3D LUT：.cube（33³，只含 LUT / 光效 / 曲线 / 混色 / 分级）")
            }.onFailure {
                postMessage("导出 LUT 失败：${it.message}")
            }
        }
    }

    /** 导入 Lightroom / Camera Raw 的 .xmp 预设：映射成当前参数（保留构图 / 水印等非颜色设置） */
    fun importXmp(uri: Uri) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { manager.parseXmp(uri) } }
                .onSuccess { parsed ->
                    val current = _state.value.params
                    val merged = current.copy(
                        lutPath = null,
                        lutStrength = 1f,
                        adjustments = parsed.adjustments,
                        toneCurve = parsed.toneCurve,
                        hsl = parsed.hsl,
                        colorGrading = parsed.colorGrading,
                        detail = parsed.detail,
                        film = parsed.film
                    )
                    setParams(merged)
                    postMessage("已导入 Lightroom 预设：${XmpPreset.describe(parsed)}")
                }
                .onFailure { postMessage("导入 XMP 失败：${it.message}") }
        }
    }

    /** 重新打开最近编辑过的图片（图片被系统清理 / 授权失效时提示重新选择） */
    fun openRecent(edit: RecentEdit) {
        val uri = runCatching { Uri.parse(edit.uri) }.getOrNull()
        if (uri == null) {
            postMessage("无法打开该图片，请重新选择")
            return
        }
        loadImage(uri, presetParams = edit.params)
    }

    private fun recordRecent(uri: Uri, name: String, params: EditParams) {
        val item = RecentEdit(uri.toString(), name, System.currentTimeMillis(), params)
        val list = RecentStore.upsert(_state.value.recentEdits, item)
        _state.update { it.copy(recentEdits = list) }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { RecentStore.save(recentFile(), list) } }
        }
    }

    // ---------------------------------------------------------------- 内部

    /** 用当前参数重算预览图；被取消时丢弃结果 */
    private suspend fun renderPreview(params: EditParams) {
        val source = previewSource ?: return
        val base = withContext(Dispatchers.Default) { ensureBase(source, params.geometry, params.healSpots) }
        val rendered = runCatching {
            manager.renderPreview(base, params, exif, gpu = _state.value.gpuEnabled)
        }.getOrNull()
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
