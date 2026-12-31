package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.HslColor
import java.io.IOException
import kotlin.math.roundToInt

/**
 * AI 编排层：提示词 → 后端推理 → 容错解析 → 结构化结果。
 *
 * 纯 Kotlin（不依赖 Android），网络调用由调用方放到 IO 线程；
 * 后端可注入，便于 JVM 单测覆盖模型回退与解析链路。
 */
object AiEngine {

    /** 依次尝试候选模型；只有「模型相关」的 HTTP 错误才换模型 */
    fun analyze(
        request: AiRequest,
        imageBase64: String?,
        backend: AiTextBackend = AiBackends.backend(request.config)
    ): AiResult {
        val prompt = AiPrompt.build(request)
        var lastError: Exception? = null
        for (model in AiBackends.models(request.config)) {
            try {
                val text = backend.generate(prompt, imageBase64, request.config, model)
                return AiResponseParser.parse(text, request.task, model)
            } catch (e: AiHttpException) {
                if (e.isModelIssue) {
                    lastError = e
                    continue
                }
                throw IllegalStateException(e.readable, e)
            } catch (e: IOException) {
                throw IllegalStateException("网络请求失败：${e.message}", e)
            } catch (e: IllegalArgumentException) {
                // 解析失败：换模型重试一次，仍失败则抛出可读错误
                lastError = e
                continue
            }
        }
        throw IllegalStateException(
            "没有可用的 AI 模型：" + (lastError?.message ?: "未知原因"),
            lastError
        )
    }

    /**
     * 云端失败时的兜底：用本地统计给出建议，并附上失败原因供 UI 展示。
     */
    fun fallback(stats: AiImageStats, reason: String): AiResult {
        val local = LocalSceneAdvisor.suggest(stats)
        return local.copy(critique = "${local.critique}\n云端不可用：$reason")
    }

    /** 把当前参数变成给模型看的紧凑摘要（CRITIQUE / 增量指令用） */
    fun currentSummary(params: EditParams): String = buildString {
        val a = params.adjustments
        fun item(name: String, value: Float, unit: String = "") {
            if (kotlin.math.abs(value) >= 0.5f) {
                append(name).append('=').append(value.roundToInt()).append(unit).append(' ')
            }
        }
        append("已生效全局参数：")
        item("曝光", a.exposure); item("亮度", a.brightness); item("对比", a.contrast)
        item("高光", a.highlights); item("阴影", a.shadows); item("白色", a.whites)
        item("黑色", a.blacks); item("饱和", a.saturation); item("自然饱和", a.vibrance)
        item("色温", a.temperature); item("色调", a.tint); item("暗角", a.vignette)
        item("颗粒", a.grain)
        if (a.isNeutral) append("（全部中性）")
        append('\n')
        append("LUT：").append(params.lutPath?.substringAfterLast('/') ?: "无")
        append("，强度 ").append((params.lutStrength * 100).roundToInt()).append("%\n")
        append("曲线：").append(if (params.toneCurve.isIdentity) "恒等" else "已调整")
        append("；混色：")
        val hsl = HslColor.entries.filter { !params.hsl.band(it).isNeutral }.map { it.label }
        append(if (hsl.isEmpty()) "中性" else hsl.joinToString("、"))
        append("；分级：").append(if (params.colorGrading.isNeutral) "中性" else "已着色")
        append('\n')
        append("细节：").append(if (params.detail.isNeutral) "中性" else "已调整")
        append("；胶片：").append(if (params.film.isNeutral) "中性" else "已启用")
        append("；局部蒙版 ").append(params.localMasks.count { it.isEffective }).append(" 个")
        append("；几何：").append(if (params.geometry.isIdentity) "未调整" else "已调整")
    }

    /** 内置 LUT 清单文本（动态生成，新增风格后 AI 自动能推荐） */
    fun lutChoices(choices: List<Pair<String, String>>): String =
        choices.joinToString(" | ") { "${it.first}（${it.second}）" }
}
