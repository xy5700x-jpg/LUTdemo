package com.example.lutdemo.core.automation

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * 规则化自动化：按拍摄参数 / 画面场景自动挑选编辑方案。
 *
 * 纯数据 + 纯函数，规则存本机 JSON，批量导出与 AI 批量都能复用同一套判定，
 * 因此「导入时自动套预设」「高 ISO 自动降噪」「夜景自动用某套配方」这类
 * 同类 App 的工作流不需要云端或新 SDK。
 */

@Serializable
enum class RuleField(val label: String) {
    ISO("ISO"),
    MAKE("品牌"),
    MODEL("机型"),
    LENS("镜头"),
    SCENE("场景"),
    WIDTH("宽度"),
    HEIGHT("高度"),
    IS_RAW("是否 RAW"),
    MEAN_LUMA("平均亮度")
}

@Serializable
enum class RuleOp(val label: String) {
    GT("大于"), GTE("不小于"), LT("小于"), LTE("不大于"), EQ("等于"), CONTAINS("包含")
}

/** 动作：套用内置配方（recipeId）/ 自定义预设名，附带可选强度 */
@Serializable
data class RuleAction(
    val recipeId: String = "",
    val presetName: String = "",
    val strength: Float = 1f
) {
    val hasEffect: Boolean get() = recipeId.isNotBlank() || presetName.isNotBlank()
}

@Serializable
data class RuleCondition(
    val field: RuleField = RuleField.ISO,
    val op: RuleOp = RuleOp.GTE,
    val value: String = ""
)

@Serializable
data class EditRule(
    val id: Long = 0L,
    val name: String = "规则",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val conditions: List<RuleCondition> = emptyList(),
    val action: RuleAction = RuleAction()
)

/** 判定上下文：从 EXIF / 场景统计 / 位图尺寸组装 */
data class RuleContext(
    val iso: Int = 0,
    val make: String = "",
    val model: String = "",
    val lens: String = "",
    val scene: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val isRaw: Boolean = false,
    val meanLuma: Float = 0.5f
)

object EditRules {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    fun encode(rules: List<EditRule>): String = json.encodeToString(rules)

    fun decode(text: String): List<EditRule> = runCatching {
        json.decodeFromString<List<EditRule>>(text)
    }.getOrDefault(emptyList())

    /** 单条规则命中：所有条件都满足（AND） */
    fun matches(rule: EditRule, ctx: RuleContext): Boolean =
        rule.enabled && rule.action.hasEffect &&
            rule.conditions.all { matches(it, ctx) }

    fun matches(condition: RuleCondition, ctx: RuleContext): Boolean {
        val value = condition.value.trim()
        return when (condition.field) {
            RuleField.SCENE -> stringMatch(ctx.scene, condition.op, value)
            RuleField.MAKE -> stringMatch(ctx.make, condition.op, value)
            RuleField.MODEL -> stringMatch(ctx.model, condition.op, value)
            RuleField.LENS -> stringMatch(ctx.lens, condition.op, value)
            RuleField.IS_RAW -> stringMatch(if (ctx.isRaw) "1" else "0", condition.op, value)
            RuleField.ISO -> numberMatch(ctx.iso.toFloat(), condition.op, value)
            RuleField.WIDTH -> numberMatch(ctx.width.toFloat(), condition.op, value)
            RuleField.HEIGHT -> numberMatch(ctx.height.toFloat(), condition.op, value)
            RuleField.MEAN_LUMA -> numberMatch(ctx.meanLuma, condition.op, value)
        }
    }

    /** 按优先级选出第一条命中规则（同优先级保持列表顺序） */
    fun select(rules: List<EditRule>, ctx: RuleContext): EditRule? =
        rules.sortedByDescending { it.priority }
            .firstOrNull { matches(it, ctx) }

    /** 预置规则：用户第一次打开就能看到可用示例 */
    fun defaults(): List<EditRule> = listOf(
        EditRule(
            id = 1L, name = "高 ISO 自动降噪配方", priority = 20,
            conditions = listOf(RuleCondition(RuleField.ISO, RuleOp.GTE, "1600")),
            action = RuleAction(recipeId = "airy", strength = 0.8f)
        ),
        EditRule(
            id = 2L, name = "夜景自动氛围", priority = 10,
            conditions = listOf(RuleCondition(RuleField.MEAN_LUMA, RuleOp.LT, "0.35")),
            action = RuleAction(recipeId = "night_blue", strength = 0.9f)
        )
    )

    private fun numberMatch(actual: Float, op: RuleOp, value: String): Boolean {
        val expected = value.toFloatOrNull() ?: return false
        return when (op) {
            RuleOp.GT -> actual > expected
            RuleOp.GTE -> actual >= expected
            RuleOp.LT -> actual < expected
            RuleOp.LTE -> actual <= expected
            RuleOp.EQ -> abs(actual - expected) < 0.001f
            RuleOp.CONTAINS -> actual.toString().contains(value)
        }
    }

    private fun stringMatch(actual: String, op: RuleOp, value: String): Boolean {
        val a = actual.trim()
        return when (op) {
            RuleOp.EQ -> a.equals(value, ignoreCase = true)
            RuleOp.CONTAINS -> a.contains(value, ignoreCase = true)
            else -> {
                val left = a.toFloatOrNull()
                val right = value.toFloatOrNull()
                if (left != null && right != null) numberMatch(left, op, value)
                else when (op) {
                    RuleOp.GT -> a > value
                    RuleOp.GTE -> a >= value
                    RuleOp.LT -> a < value
                    RuleOp.LTE -> a <= value
                    else -> false
                }
            }
        }
    }
}
