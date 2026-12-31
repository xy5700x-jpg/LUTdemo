package com.example.lutdemo.core.params

import com.example.lutdemo.core.watermark.WatermarkMode
import java.util.Locale

/**
 * 「调整概览」：把当前 [EditParams] 里所有偏离默认值的改动汇总成可读清单。
 *
 * 纯 Kotlin、无 Android 依赖，便于 JVM 单测。用途：
 * - 让用户一眼看清「这张图到底改了什么」（复杂编辑器里很容易忘）
 * - 配合步骤历史 / 工程文件，快速核对当前状态
 *
 * 只统计真正生效的改动：中性 / 恒等 / 未启用的项不计入。
 */
object EditSummary {

    /** 一条改动：[category] 为分组名，[detail] 为具体描述 */
    data class Item(val category: String, val detail: String)

    data class Summary(val items: List<Item>) {
        val changedCount: Int get() = items.size
        val isEmpty: Boolean get() = items.isEmpty()
    }

    fun of(p: EditParams): Summary {
        val items = mutableListOf<Item>()

        // LUT
        if (!p.lutPath.isNullOrBlank() && p.lutStrength > 0f) {
            val name = p.lutPath.substringAfterLast('/')
            items += Item("LUT", "$name · 强度 ${(p.lutStrength * 100).toInt()}%")
        }

        // 全局基础调色：逐项列出非中性值
        val a = p.adjustments
        fun add(label: String, value: Float, suffix: String = "") {
            if (value != 0f) items += Item("光效 / 颜色", "$label ${fmt(value)}$suffix")
        }
        if (a.exposure != 0f) items += Item("光效 / 颜色", "曝光 ${fmt(a.exposure / 100f * 2f)} EV")
        add("亮度", a.brightness)
        add("对比度", a.contrast)
        add("高光", a.highlights)
        add("阴影", a.shadows)
        add("白色色阶", a.whites)
        add("黑色色阶", a.blacks)
        add("色温", a.temperature)
        add("色调", a.tint)
        add("自然饱和度", a.vibrance)
        add("饱和度", a.saturation)
        if (a.vignette != 0f) items += Item("效果", "暗角 ${fmt(a.vignette)}")
        if (a.grain != 0f) items += Item("胶片", "颗粒 ${fmt(a.grain)}")

        // 其余分组：按「是否生效」给一条概括
        if (!p.toneCurve.isIdentity) items += Item("曲线", "已调整 RGB 曲线")
        if (!p.hsl.isNeutral) items += Item("混色", "已调整 8 色 HSL")
        if (!p.colorGrading.isNeutral) items += Item("分级", "已调整阴影 / 中间 / 高光")
        if (!p.detail.isNeutral) items += Item("细节", "锐化 / 清晰度 / 纹理 / 去雾 / 降噪")
        if (!p.film.isNeutral) items += Item("胶片", "辉光 / 漏光 / 柔焦 / 色差")
        if (!p.geometry.isIdentity) items += Item("裁剪 / 几何", "已裁剪 / 旋转 / 拉直")
        if (!p.lens.isNeutral) items += Item("镜头校正", "畸变 / 暗角 / 色散")
        if (!p.overlay.isNeutral) items += Item("叠加", "双重曝光 / 纹理叠加")
        if (p.frame.enabled) items += Item("画框", "留白画框 / EXIF 文字")

        val activeMasks = p.localMasks.count { it.isEffective }
        if (activeMasks > 0) items += Item("局部蒙版", "$activeMasks 个生效")
        if (p.healSpots.isNotEmpty()) items += Item("修复", "${p.healSpots.size} 个修复点")

        val wm = p.watermark
        val wmActive = when (wm.mode) {
            WatermarkMode.NONE -> false
            WatermarkMode.CUSTOM -> wm.text.isNotBlank()
            else -> true
        }
        if (wmActive || wm.hasImage) items += Item("水印", "文字 / logo 水印")

        return Summary(items)
    }

    /** 整数显示整数，小数保留一位；正数带 + 号便于看出方向 */
    private fun fmt(value: Float): String {
        val rounded = kotlin.math.round(value).toInt()
        val mag = kotlin.math.abs(value - rounded)
        val body = if (mag < 0.05f) rounded.toString() else String.format(Locale.US, "%.1f", value)
        return if (value > 0f && !body.startsWith("+")) "+$body" else body
    }
}