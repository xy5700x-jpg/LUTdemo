package com.example.lutdemo.core.adjust

/**
 * 白平衡吸管：根据取样的 RGB 平均值，反推出能让画面变中性的色温 / 色调参数。
 *
 * 推导与 [ToneLutBuilder.whiteBalanceOffset] 的白平衡模型严格一致：
 * - 色温 t：R 加 t·30/255、B 减 t·30/255（t = temperature/100）
 * - 色调 u：R、B 各加 u·15/255，G 减 u·30/255（u = tint/100）
 *
 * 代入求解即可得到独立的两条公式（色温只改 R/B 差值，不改变 R+B 总量，所以两者互不干扰）。
 */
object WhiteBalancePicker {

    /** 建议的色温 / 色调参数，范围 -100..100 */
    data class Suggestion(val temperature: Float, val tint: Float)

    /**
     * @param red   取样区域平均 R，0..255
     * @param green 取样区域平均 G，0..255
     * @param blue  取样区域平均 B，0..255
     */
    fun suggest(red: Float, green: Float, blue: Float): Suggestion {
        if (red <= 0f && green <= 0f && blue <= 0f) return Suggestion(0f, 0f)
        val r = red / 255f
        val g = green / 255f
        val b = blue / 255f
        // 目标：R' = B'。色温偏移 wb = t*30/255（R+w，B-w）→ w = (b - r) / 2 → t = w * 255 / 30
        val w = (b - r) / 2f
        val temperature = (w * 255f / 30f * 100f).coerceIn(-100f, 100f)
        // 目标：(R'+B')/2 = G'。色调偏移 u*30/255 会让 (R+B)/2 增加 1.5u、G 减少 u → u = -delta / 1.5
        val delta = (r + b) / 2f - g
        val u = -delta / 1.5f
        val tint = (u * 255f / 30f * 100f).coerceIn(-100f, 100f)
        return Suggestion(temperature, tint)
    }
}
