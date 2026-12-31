package com.example.lutdemo.core.export

import android.content.Context
import android.net.Uri
import com.example.lutdemo.core.ImageProcessManager
import com.example.lutdemo.core.ai.AiBatchOptions
import com.example.lutdemo.core.ai.AiBatchPlanner
import com.example.lutdemo.core.ai.AiConfig
import com.example.lutdemo.core.ai.AiEngine
import com.example.lutdemo.core.ai.AiImageEncoder
import com.example.lutdemo.core.ai.AiResult
import com.example.lutdemo.core.automation.EditRule
import com.example.lutdemo.core.automation.EditRules
import com.example.lutdemo.core.automation.RuleContext
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.Recipes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 批量任务类型：普通批量导出（共用参数）/ AI 批量（每张独立分析） */
enum class BatchKind { PLAIN, AI }

/** 提交给前台服务的完整任务描述（进程内传递，不经过持久化） */
data class BatchRequest(
    val kind: BatchKind = BatchKind.PLAIN,
    val uris: List<Uri> = emptyList(),
    val settings: ExportSettings = ExportSettings(),
    val params: EditParams = EditParams(),
    val aiOptions: AiBatchOptions? = null,
    val aiConfig: AiConfig = AiConfig(),
    val lutChoices: String = "",
    /** 内置 LUT id → 私有目录路径，供规则命中配方时解析 */
    val lutPaths: Map<String, String> = emptyMap(),
    val rules: List<EditRule> = emptyList(),
    val rulesEnabled: Boolean = false
)

/** 进度快照：UI 状态栏与通知栏共用 */
data class BatchProgress(
    val running: Boolean = false,
    val kind: BatchKind = BatchKind.PLAIN,
    val total: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val exported: Int = 0,
    val offline: Int = 0,
    val cloud: Int = 0,
    val current: String = "",
    val model: String = "",
    val message: String? = null,
    val cancelled: Boolean = false
)

/**
 * 进程内批量执行器：由前台服务持有，生命周期与 Activity / ViewModel 无关。
 *
 * 因此批量导出、AI 批量、规则自动化在离开页面甚至 Activity 被销毁后仍会继续，
 * 进度通过 [progress] 同时驱动页面状态栏和通知栏。
 */
object BatchRunner {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _progress = MutableStateFlow(BatchProgress())
    val progress: StateFlow<BatchProgress> = _progress.asStateFlow()
    private var job: Job? = null

    /** 进程内待提交任务（由前台服务取走执行） */
    @Volatile
    private var pending: BatchRequest? = null

    fun enqueue(request: BatchRequest) { pending = request }

    fun takePending(): BatchRequest? {
        val value = pending
        pending = null
        return value
    }

    fun start(context: Context, request: BatchRequest) {
        if (request.uris.isEmpty()) return
        cancel()
        val app = context.applicationContext
        job = scope.launch {
            _progress.value = BatchProgress(
                running = true, kind = request.kind, total = request.uris.size,
                current = "第 1/${request.uris.size} 张",
                model = if (request.kind == BatchKind.AI) request.aiConfig.model else "本机渲染"
            )
            var done = 0; var failed = 0; var exported = 0
            var offline = 0; var cloud = 0
            val errors = ArrayList<String>()
            var cancelled = false
            try {
                val manager = ImageProcessManager(app)
                val options = request.aiOptions ?: AiBatchOptions()
                val isAi = request.kind == BatchKind.AI
                val useCloud = isAi && AiBatchPlanner.needsCloud(request.aiConfig, options)
                var maskId = 1_000_000L
                val cache = HashMap<String, AiResult>()

                request.uris.forEachIndexed { index, uri ->
                    ensureActive()
                    update { it.copy(current = "第 ${index + 1}/${request.uris.size} 张") }
                    try {
                        val loaded = manager.loadForEditing(uri)
                        try {
                            val stats = AiImageEncoder.stats(loaded.bitmap)
                            val ruleParams = if (request.rulesEnabled) {
                                resolveRules(app, request, loaded.exif, loaded.bitmap.width, loaded.bitmap.height, stats, uri)
                            } else null
                            val base = ruleParams ?: if (isAi) {
                                AiBatchPlanner.baseParams(options, request.params)
                            } else request.params

                            val files = if (!isAi) {
                                manager.export(
                                    uri, base, loaded.exif,
                                    request.settings.format, request.settings.quality,
                                    request.settings.keepExif, request.settings, seq = index + 1
                                )
                                1
                            } else {
                                val key = AiBatchPlanner.cacheKey(
                                    uri.toString(), options, request.aiConfig, base.hashCode()
                                )
                                val ai = cache[key] ?: if (useCloud) {
                                    // 纯文本模型不上传图，改发每张图自己的统计摘要
                                    val preview = if (request.aiConfig.sendImage) {
                                        AiImageEncoder.encodePreview(loaded.bitmap)
                                    } else null
                                    runCatching {
                                        AiEngine.analyze(
                                            AiBatchPlanner.requestFor(
                                                options, request.aiConfig, request.lutChoices,
                                                statsSummary = if (request.aiConfig.sendImage) "" else stats.summary()
                                            ),
                                            preview
                                        )
                                    }.getOrElse { e ->
                                        AiEngine.fallback(stats, AiBatchPlanner.readableError(e))
                                    }
                                } else {
                                    AiEngine.fallback(stats, AiBatchPlanner.offlineReason(request.aiConfig, options))
                                }
                                if (!ai.offline) cache[key] = ai
                                if (ai.offline) offline++ else cloud++
                                val variants = AiBatchPlanner.variantsOf(ai, options)
                                if (variants.isEmpty()) error("AI 未给出可用方案")
                                var count = 0
                                variants.forEachIndexed { vi, variant ->
                                    ensureActive()
                                    val outcome = AiBatchPlanner.paramsFor(variant, base, null, maskId, options)
                                    maskId = outcome.nextMaskId
                                    val perFile = AiBatchPlanner.settingsFor(
                                        request.settings, variant, options, variants.size
                                    )
                                    manager.export(
                                        uri, outcome.params, loaded.exif,
                                        perFile.format, perFile.quality, perFile.keepExif,
                                        perFile, seq = AiBatchPlanner.seqOf(index, vi, variants.size)
                                    )
                                    count++
                                }
                                update { it.copy(model = if (ai.offline) "离线顾问" else ai.model) }
                                count
                            }
                            exported += files
                            done++
                        } finally {
                            if (!loaded.bitmap.isRecycled) loaded.bitmap.recycle()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        failed++
                        if (errors.size < 3) errors += "第 ${index + 1} 张：" + AiBatchPlanner.readableError(e)
                    }
                    update {
                        it.copy(done = done + failed, failed = failed, exported = exported, offline = offline)
                    }
                }
                update {
                    it.copy(
                        running = false, message = buildString {
                            append(if (isAi) "AI 批量完成" else "批量导出完成")
                            append("：处理 ").append(done).append('/').append(request.uris.size)
                            append(" 张，导出 ").append(exported).append(" 个文件")
                            if (cloud > 0 || offline > 0) append("（云端 ").append(cloud).append(" / 离线 ").append(offline).append('）')
                            if (failed > 0) append("，失败 ").append(failed).append(" 张")
                            if (errors.isNotEmpty()) append("：").append(errors.first())
                        }
                    )
                }
            } catch (e: CancellationException) {
                cancelled = true
                update {
                    it.copy(running = false, cancelled = true, message = "已取消批量任务（已完成 $done 张）")
                }
            } finally {
                if (!cancelled) Unit
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }

    /** 消费一次性消息，避免通知栏与 Snackbar 重复弹出 */
    fun consumeMessage() {
        _progress.update { it.copy(message = null) }
    }

    private fun update(block: (BatchProgress) -> BatchProgress) {
        _progress.update(block)
    }

    /** 规则命中时用内置配方参数覆盖基线（强度由规则动作给出） */
    private fun resolveRules(
        context: Context,
        request: BatchRequest,
        exif: com.example.lutdemo.core.ExifInfo,
        width: Int,
        height: Int,
        stats: com.example.lutdemo.core.ai.AiImageStats,
        uri: Uri
    ): EditParams? {
        val scene = com.example.lutdemo.core.ai.LocalSceneAdvisor
            .suggest(stats).variants.firstOrNull()?.scene.orEmpty()
        val ctx = RuleContext(
            iso = exif.iso ?: 0,
            make = exif.make.orEmpty(),
            model = exif.model.orEmpty(),
            lens = exif.lens.orEmpty(),
            scene = scene,
            width = width,
            height = height,
            isRaw = runCatching {
                com.example.lutdemo.core.raw.RawLoader.isRaw(context.contentResolver, uri)
            }.getOrDefault(false),
            meanLuma = stats.meanLuma
        )
        val rule = EditRules.select(request.rules, ctx) ?: return null
        val recipe = Recipes.BUILT_IN.firstOrNull { it.id == rule.action.recipeId } ?: return null
        val path = request.lutPaths[recipe.lutId]
        return recipe.params.copy(lutPath = path ?: recipe.params.lutPath)
    }
}
