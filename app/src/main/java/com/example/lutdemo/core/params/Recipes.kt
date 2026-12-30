package com.example.lutdemo.core.params

/**
 * 内置「风格配方」：把 LUT + 光效 + 曲线 + 色彩分级 + 颗粒打包成一键预设。
 *
 * 参考 Lightroom 的预设 / Snapseed 的样式、VSCO 的胶片滤镜：
 * 用户点一下就能得到完整风格，而不是只换一个 LUT。
 *
 * 配方里的 [lutId] 对应 [com.example.lutdemo.core.lut.BuiltInLuts] 的 id，
 * 应用时由 UI 层解析成私有目录下的实际路径；为 null 表示不套 LUT。
 */
data class Recipe(
    val id: String,
    val name: String,
    /** 一句话风格说明，卡片副标题 */
    val subtitle: String,
    val lutId: String?,
    val params: EditParams
)

object Recipes {

    val BUILT_IN: List<Recipe> = listOf(
        Recipe(
            id = "fuji",
            name = "富士经典",
            subtitle = "暖调胶片 · 微光收尾",
            lutId = "fuji_classic",
            params = EditParams(
                lutStrength = 0.85f,
                adjustments = Adjustments(
                    contrast = 6f, highlights = -18f, shadows = 14f,
                    temperature = 5f, vibrance = 6f,
                    grain = 22f, grainSize = 35f, vignette = 10f
                ),
                toneCurve = ToneCurve(
                    master = listOf(
                        CurvePoint(0f, 0.035f), CurvePoint(0.28f, 0.26f),
                        CurvePoint(0.72f, 0.79f), CurvePoint(1f, 0.955f)
                    )
                )
            )
        ),
        Recipe(
            id = "portra",
            name = "人像暖肤",
            subtitle = "柔和肤色 · 高光微暖",
            lutId = "portra_warm",
            params = EditParams(
                lutStrength = 0.8f,
                adjustments = Adjustments(
                    highlights = -12f, shadows = 12f, temperature = 8f,
                    vibrance = 12f, saturation = -4f,
                    grain = 15f, grainSize = 40f
                ),
                colorGrading = ColorGrading(
                    shadows = SplitTone(hue = 30f, saturation = 6f),
                    highlights = SplitTone(hue = 42f, saturation = 10f),
                    balance = 10f
                ),
                toneCurve = ToneCurve(
                    master = listOf(CurvePoint(0f, 0.02f), CurvePoint(1f, 0.98f))
                )
            )
        ),
        Recipe(
            id = "teal_orange",
            name = "电影青橙",
            subtitle = "冷阴影 · 暖高光",
            lutId = "teal_orange",
            params = EditParams(
                lutStrength = 0.85f,
                adjustments = Adjustments(
                    contrast = 14f, shadows = 8f, highlights = -15f,
                    temperature = 2f, vibrance = 10f, grain = 12f
                ),
                colorGrading = ColorGrading(
                    shadows = SplitTone(hue = 190f, saturation = 22f),
                    highlights = SplitTone(hue = 32f, saturation = 18f),
                    balance = 8f
                ),
                toneCurve = ToneCurve(
                    master = listOf(
                        CurvePoint(0f, 0.03f), CurvePoint(0.25f, 0.21f),
                        CurvePoint(0.75f, 0.80f), CurvePoint(1f, 0.97f)
                    )
                )
            )
        ),
        Recipe(
            id = "night_blue",
            name = "冷调夜蓝",
            subtitle = "压光提蓝 · 暗角氛围",
            lutId = "cinematic_blue",
            params = EditParams(
                lutStrength = 0.8f,
                adjustments = Adjustments(
                    exposure = -4f, contrast = 10f, shadows = -8f, highlights = -12f,
                    temperature = -14f, saturation = -6f,
                    grain = 20f, vignette = 18f
                ),
                colorGrading = ColorGrading(
                    shadows = SplitTone(hue = 220f, saturation = 18f),
                    highlights = SplitTone(hue = 210f, saturation = 8f)
                )
            )
        ),
        Recipe(
            id = "airy",
            name = "日系通透",
            subtitle = "轻曝光 · 抬阴影",
            lutId = "bright_airy",
            params = EditParams(
                lutStrength = 0.85f,
                adjustments = Adjustments(
                    exposure = 10f, contrast = -8f, highlights = -10f, shadows = 16f,
                    temperature = -3f, vibrance = 10f, grain = 6f
                ),
                toneCurve = ToneCurve(
                    master = listOf(
                        CurvePoint(0f, 0.04f), CurvePoint(0.3f, 0.33f),
                        CurvePoint(0.75f, 0.82f), CurvePoint(1f, 0.985f)
                    )
                )
            )
        ),
        Recipe(
            id = "bw",
            name = "高反差黑白",
            subtitle = "去色 · 强反差 · 粗颗粒",
            lutId = "bw_contrast",
            params = EditParams(
                lutStrength = 0.9f,
                adjustments = Adjustments(
                    contrast = 18f, highlights = -10f, shadows = -6f, saturation = -100f,
                    grain = 26f, grainSize = 45f, vignette = 14f
                ),
                toneCurve = ToneCurve(
                    master = listOf(
                        CurvePoint(0f, 0.01f), CurvePoint(0.3f, 0.22f),
                        CurvePoint(0.7f, 0.80f), CurvePoint(1f, 0.99f)
                    )
                )
            )
        ),
        Recipe(
            id = "hk_retro",
            name = "复古港风",
            subtitle = "褪色黑位 · 青影暖光",
            lutId = "sample_warm",
            params = EditParams(
                lutStrength = 0.75f,
                adjustments = Adjustments(
                    contrast = 12f, highlights = -12f, shadows = 10f, temperature = 10f,
                    vibrance = 8f, saturation = -2f,
                    grain = 28f, grainSize = 40f, vignette = 16f
                ),
                colorGrading = ColorGrading(
                    shadows = SplitTone(hue = 160f, saturation = 14f),
                    highlights = SplitTone(hue = 45f, saturation = 14f)
                ),
                toneCurve = ToneCurve(
                    master = listOf(
                        CurvePoint(0f, 0.06f), CurvePoint(0.3f, 0.28f),
                        CurvePoint(0.7f, 0.78f), CurvePoint(1f, 0.93f)
                    )
                )
            )
        ),
        Recipe(
            id = "morandi",
            name = "莫兰迪",
            subtitle = "低饱和 · 低对比 · 静谧",
            lutId = null,
            params = EditParams(
                adjustments = Adjustments(
                    saturation = -30f, contrast = -6f, shadows = 14f, highlights = -10f,
                    temperature = 4f, vibrance = -8f, grain = 10f
                ),
                colorGrading = ColorGrading(
                    shadows = SplitTone(hue = 200f, saturation = 8f),
                    highlights = SplitTone(hue = 60f, saturation = 8f)
                ),
                toneCurve = ToneCurve(
                    master = listOf(
                        CurvePoint(0f, 0.05f), CurvePoint(0.35f, 0.36f),
                        CurvePoint(0.7f, 0.72f), CurvePoint(1f, 0.96f)
                    )
                )
            )
        )
    )

    /** 按 id 查配方（预设导入 / 测试用） */
    fun byId(id: String): Recipe? = BUILT_IN.firstOrNull { it.id == id }
}
