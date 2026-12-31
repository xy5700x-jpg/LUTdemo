package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.LocalAdjustments

/**
 * 端侧场景增强 / 人像分区建议：不调用云端，也不生成像素，
 * 只把统计特征映射成几套保守的参数方案（与离线顾问互补，偏「针对性分区」）。
 */
object SceneEnhancer {

    fun suggest(stats: AiImageStats): AiResult {
        val variants = ArrayList<AiVariant>()
        if (stats.blueRatio > 0.12f || (stats.brightRatio > 0.2f && stats.warmth < -0.05f)) {
            variants += AiVariant(
                name = "天空增强", scene = "天空 / 风景", summary = "压高光、加深蓝、保留地景曝光",
                adjustments = Adjustments(highlights = -14f, contrast = 6f, vibrance = 8f),
                hsl = HslAdjustments().copy(blue = HslBand(saturation = 14f, luminance = -6f)),
                subject = AiSubjectHint(
                    left = 0f, top = 0f, right = 1f, bottom = 0.55f,
                    label = "天空", adjustments = LocalAdjustments(exposure = -6f, saturation = 10f)
                ),
                confidence = 0.75f
            )
        }
        if (stats.skinRatio > 0.05f) {
            variants += AiVariant(
                name = "人像提亮", scene = "人像", summary = "轻微提亮面部、降对比、柔化肤色",
                adjustments = Adjustments(exposure = 5f, highlights = -8f, contrast = -4f, vibrance = 4f),
                detail = DetailAdjustments(clarity = -5f),
                subject = AiSubjectHint(
                    left = 0.28f, top = 0.12f, right = 0.72f, bottom = 0.7f,
                    label = "人物", adjustments = LocalAdjustments(exposure = 10f, temperature = 3f)
                ),
                confidence = 0.72f
            )
        }
        if (stats.darkRatio > 0.3f || stats.meanLuma < 0.35f) {
            variants += AiVariant(
                name = "夜景通透", scene = "夜景", summary = "提暗部、去雾、控噪点",
                adjustments = Adjustments(shadows = 16f, blacks = 6f, contrast = 8f),
                detail = DetailAdjustments(dehaze = 10f, denoise = 12f, clarity = 4f),
                confidence = 0.7f
            )
        }
        if (variants.isEmpty()) {
            variants += AiVariant(name = "通用微调", scene = "通用", summary = "轻微提亮暗部并加一点通透感",
                adjustments = Adjustments(shadows = 8f, contrast = 4f), confidence = 0.5f)
        }
        return AiResult(
            task = AiTask.STYLES,
            variants = variants.take(3),
            critique = "端侧场景增强：按画面统计给出 ${variants.size} 套分区方案，可逐套应用或调强度。",
            model = "on-device",
            offline = true
        )
    }
}
