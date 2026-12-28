package com.example.lutdemo.core.lut

/**
 * 内置风格 LUT 清单。
 *
 * 这些 `.cube` 文件都在 `assets/luts/` 下，由通用影调算法合成（非任何厂商的官方 LUT），
 * 用于「没有 LUT 文件也能直接预览滤镜效果」。首次使用时会被复制到应用私有目录。
 */
object BuiltInLuts {

    /** 一个内置风格 */
    data class Preset(
        val id: String,
        val name: String,
        /** assets 内路径 */
        val assetPath: String
    )

    val ALL: List<Preset> = listOf(
        Preset("teal_orange", "电影青橙", "luts/teal_orange.cube"),
        Preset("portra_warm", "人像暖肤", "luts/portra_warm.cube"),
        Preset("fuji_classic", "富士经典", "luts/fuji_classic.cube"),
        Preset("cinematic_blue", "冷调夜蓝", "luts/cinematic_blue.cube"),
        Preset("bright_airy", "通透日系", "luts/bright_airy.cube"),
        Preset("bw_contrast", "高反差黑白", "luts/bw_contrast.cube"),
        Preset("sample_warm", "暖调示例", "luts/sample_warm.cube")
    )

    /** 按 id 查（AI 返回的 lut 字段用它映射） */
    fun byId(id: String?): Preset? =
        ALL.firstOrNull { it.id.equals(id, ignoreCase = true) }
}
