package com.example.lutdemo.core.lut

/**
 * 内置风格 LUT 清单。
 *
 * 本文件由 `tools/generate_luts.py` 自动生成，请勿手改：
 * 新增 / 调整风格请修改脚本里的 `LUTS`，然后重新运行脚本。
 *
 * 所有 `.cube` 都在 `assets/luts/` 下，由通用影调算法在 OKLab 色彩空间合成
 * （非任何厂商的官方 LUT），首次使用时复制到应用私有目录。
 */
object BuiltInLuts {

    /** 一个内置风格 */
    data class Preset(
        val id: String,
        val name: String,
        /** 分类：胶片 / 电影 / 日系 / 氛围 / 黑白 */
        val group: String,
        /** 一句话风格说明 */
        val subtitle: String,
        /** assets 内路径 */
        val assetPath: String
    )

    /** 分类显示顺序 */
    val GROUPS: List<String> = listOf("胶片", "电影", "日系", "氛围", "黑白")

    /**
     * 内容版本：重新生成 LUT 后自增。
     * 应用启动时会比对此版本，旧版本残留在私有目录里的文件会被覆盖刷新。
     */
    const val VERSION = 3

    val ALL: List<Preset> = listOf(
        Preset(
            id = "fuji_classic",
            name = "富士经典",
            group = "胶片",
            subtitle = "Classic Chrome · 冷影低饱和",
            assetPath = "luts/fuji_classic.cube"
        ),
        Preset(
            id = "portra_warm",
            name = "人像暖肤",
            group = "胶片",
            subtitle = "Kodak Portra · 柔和暖肤",
            assetPath = "luts/portra_warm.cube"
        ),
        Preset(
            id = "kodak_400",
            name = "柯达400",
            group = "胶片",
            subtitle = "Ultramax 400 · 暖调浓郁",
            assetPath = "luts/kodak_400.cube"
        ),
        Preset(
            id = "kodak_gold",
            name = "柯达金200",
            group = "胶片",
            subtitle = "Gold 200 · 金色怀旧",
            assetPath = "luts/kodak_gold.cube"
        ),
        Preset(
            id = "fuji_400h",
            name = "富士400H",
            group = "胶片",
            subtitle = "Pro 400H · 清冷通透",
            assetPath = "luts/fuji_400h.cube"
        ),
        Preset(
            id = "superia_200",
            name = "富士200",
            group = "胶片",
            subtitle = "Superia · 绿调日常",
            assetPath = "luts/superia_200.cube"
        ),
        Preset(
            id = "cinestill_800t",
            name = "钨丝800T",
            group = "胶片",
            subtitle = "CineStill 800T · 青蓝夜景",
            assetPath = "luts/cinestill_800t.cube"
        ),
        Preset(
            id = "velvia_50",
            name = "富士Velvia",
            group = "胶片",
            subtitle = "Velvia 50 · 艳丽风光",
            assetPath = "luts/velvia_50.cube"
        ),
        Preset(
            id = "agfa_vista",
            name = "爱克发200",
            group = "胶片",
            subtitle = "Agfa Vista · 暖红怀旧",
            assetPath = "luts/agfa_vista.cube"
        ),
        Preset(
            id = "teal_orange",
            name = "电影青橙",
            group = "电影",
            subtitle = "冷影暖肤 · 经典电影对比",
            assetPath = "luts/teal_orange.cube"
        ),
        Preset(
            id = "cinematic_blue",
            name = "冷调夜蓝",
            group = "电影",
            subtitle = "夜景 · 深蓝低饱和",
            assetPath = "luts/cinematic_blue.cube"
        ),
        Preset(
            id = "matrix_green",
            name = "黑客绿调",
            group = "电影",
            subtitle = "矩阵 · 冷绿高反差",
            assetPath = "luts/matrix_green.cube"
        ),
        Preset(
            id = "neon_night",
            name = "霓虹夜色",
            group = "电影",
            subtitle = "蓝紫阴影 · 洋红高光",
            assetPath = "luts/neon_night.cube"
        ),
        Preset(
            id = "dune_sand",
            name = "沙丘沙金",
            group = "电影",
            subtitle = "暖沙 · 低饱和去蓝",
            assetPath = "luts/dune_sand.cube"
        ),
        Preset(
            id = "wes_pastel",
            name = "童话粉彩",
            group = "电影",
            subtitle = "粉彩 · 高亮低对比",
            assetPath = "luts/wes_pastel.cube"
        ),
        Preset(
            id = "eighties",
            name = "八十年代",
            group = "电影",
            subtitle = "复古暖调 · 紫红暗部",
            assetPath = "luts/eighties.cube"
        ),
        Preset(
            id = "bright_airy",
            name = "通透日系",
            group = "日系",
            subtitle = "通透 · 抬阴影奶白高光",
            assetPath = "luts/bright_airy.cube"
        ),
        Preset(
            id = "seaside_blue",
            name = "镰仓海风",
            group = "日系",
            subtitle = "海风 · 青蓝明亮低饱和",
            assetPath = "luts/seaside_blue.cube"
        ),
        Preset(
            id = "forest_green",
            name = "森林绿意",
            group = "日系",
            subtitle = "橄榄绿 · 低对比森系",
            assetPath = "luts/forest_green.cube"
        ),
        Preset(
            id = "milk_white",
            name = "牛奶白",
            group = "日系",
            subtitle = "极简高亮 · 奶白低饱和",
            assetPath = "luts/milk_white.cube"
        ),
        Preset(
            id = "plum_cream",
            name = "梅子奶油",
            group = "日系",
            subtitle = "粉紫 · 奶油柔光",
            assetPath = "luts/plum_cream.cube"
        ),
        Preset(
            id = "sample_warm",
            name = "温暖日常",
            group = "氛围",
            subtitle = "暖阳 · 温柔日常",
            assetPath = "luts/sample_warm.cube"
        ),
        Preset(
            id = "hk_retro",
            name = "港风复古",
            group = "氛围",
            subtitle = "港风 · 褪色暖黄绿",
            assetPath = "luts/hk_retro.cube"
        ),
        Preset(
            id = "dusty_blue",
            name = "雾霾蓝",
            group = "氛围",
            subtitle = "灰蓝 · 低饱和冷静",
            assetPath = "luts/dusty_blue.cube"
        ),
        Preset(
            id = "sunset_orange",
            name = "日落暖橘",
            group = "氛围",
            subtitle = "日落 · 橙粉金光",
            assetPath = "luts/sunset_orange.cube"
        ),
        Preset(
            id = "bw_contrast",
            name = "高反差黑白",
            group = "黑白",
            subtitle = "Tri-X · 强反差银盐",
            assetPath = "luts/bw_contrast.cube"
        ),
        Preset(
            id = "bw_soft",
            name = "柔和银盐",
            group = "黑白",
            subtitle = "HP5 · 柔和细腻灰阶",
            assetPath = "luts/bw_soft.cube"
        ),
        Preset(
            id = "bw_selenium",
            name = "硒调暖黑",
            group = "黑白",
            subtitle = "硒调 · 紫棕暖黑",
            assetPath = "luts/bw_selenium.cube"
        ),
        Preset(
            id = "bw_cyan",
            name = "蓝晒黑白",
            group = "黑白",
            subtitle = "蓝晒 · 普鲁士蓝",
            assetPath = "luts/bw_cyan.cube"
        ),
    )

    /** 按 id 查（AI 返回的 lut 字段、内置配方用它映射） */
    fun byId(id: String?): Preset? =
        ALL.firstOrNull { it.id.equals(id, ignoreCase = true) }

    /** 按资源文件名（如 `fuji_classic.cube`）查，用于把 lutPath 显示成中文名 */
    fun byFileName(fileName: String?): Preset? =
        ALL.firstOrNull { it.assetPath.substringAfterLast('/') == fileName }
}
