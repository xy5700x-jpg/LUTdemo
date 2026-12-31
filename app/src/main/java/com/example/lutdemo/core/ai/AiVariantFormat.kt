package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.HslColor
import kotlin.math.abs
import kotlin.math.roundToInt

/** 把 AI 方案浓缩成一句可读的参数摘要（UI 展示与单测用） */
object AiVariantFormat {

    fun brief(v: AiVariant): String {
        val parts = ArrayList<String>()
        fun add(name: String, value: Float) {
            if (abs(value) >= 0.5f) parts += "$name${value.roundToInt()}"
        }
        val a = v.adjustments
        add("曝光", a.exposure); add("亮度", a.brightness); add("对比", a.contrast)
        add("高光", a.highlights); add("阴影", a.shadows); add("白色", a.whites)
        add("黑色", a.blacks); add("饱和", a.saturation); add("自然饱和", a.vibrance)
        add("色温", a.temperature); add("色调", a.tint)
        add("暗角", a.vignette); add("颗粒", a.grain)
        if (v.lutId != null) parts += "LUT:${v.lutId}"
        if (v.curve.isNotEmpty()) parts += "曲线${v.curve.size}点"
        val hsl = HslColor.entries.filter { !v.hsl.band(it).isNeutral }
        if (hsl.isNotEmpty()) parts += "混色:${hsl.joinToString("/") { it.label }}"
        if (!v.colorGrading.isNeutral) parts += "色彩分级"
        if (!v.detail.isNeutral) parts += "细节"
        if (!v.film.isNeutral) parts += "胶片"
        if (v.crop != null) parts += "构图建议"
        if (v.subject != null) parts += "主体蒙版"
        return if (parts.isEmpty()) "保持原状" else parts.joinToString(" · ")
    }

    /** 结果标签：模型 / 离线 / 置信度 */
    fun tag(result: AiResult, variant: AiVariant): String = buildString {
        append(if (result.offline) "离线顾问" else result.model.ifBlank { "云端模型" })
        append(" · 置信度 ").append((variant.confidence * 100).roundToInt()).append("%")
    }
}
