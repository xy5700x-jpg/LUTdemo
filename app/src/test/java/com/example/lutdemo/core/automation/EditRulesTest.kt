package com.example.lutdemo.core.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditRulesTest {

    private val ctx = RuleContext(
        iso = 3200, make = "SONY", model = "ILCE-7C", lens = "FE 35mm",
        scene = "夜景", width = 6000, height = 4000, isRaw = true, meanLuma = 0.28f
    )

    @Test
    fun `数值条件各运算符`() {
        assertTrue(EditRules.matches(RuleCondition(RuleField.ISO, RuleOp.GTE, "1600"), ctx))
        assertFalse(EditRules.matches(RuleCondition(RuleField.ISO, RuleOp.LT, "1600"), ctx))
        assertTrue(EditRules.matches(RuleCondition(RuleField.MEAN_LUMA, RuleOp.LT, "0.35"), ctx))
        assertTrue(EditRules.matches(RuleCondition(RuleField.WIDTH, RuleOp.GT, "4000"), ctx))
        assertFalse(EditRules.matches(RuleCondition(RuleField.ISO, RuleOp.EQ, "1600"), ctx))
        assertFalse(EditRules.matches(RuleCondition(RuleField.ISO, RuleOp.GTE, "abc"), ctx))
    }

    @Test
    fun `文本条件包含与等于`() {
        assertTrue(EditRules.matches(RuleCondition(RuleField.MODEL, RuleOp.CONTAINS, "7c"), ctx))
        assertTrue(EditRules.matches(RuleCondition(RuleField.MAKE, RuleOp.EQ, "sony"), ctx))
        assertTrue(EditRules.matches(RuleCondition(RuleField.SCENE, RuleOp.EQ, "夜景"), ctx))
        assertTrue(EditRules.matches(RuleCondition(RuleField.IS_RAW, RuleOp.EQ, "1"), ctx))
        assertFalse(EditRules.matches(RuleCondition(RuleField.LENS, RuleOp.CONTAINS, "Canon"), ctx))
    }

    @Test
    fun `多条件为 AND 且停用规则不命中`() {
        val rule = EditRule(
            id = 1L, name = "高感夜景",
            conditions = listOf(
                RuleCondition(RuleField.ISO, RuleOp.GTE, "1600"),
                RuleCondition(RuleField.MEAN_LUMA, RuleOp.LT, "0.35")
            ),
            action = RuleAction(recipeId = "night_blue")
        )
        assertTrue(EditRules.matches(rule, ctx))
        assertFalse(EditRules.matches(rule.copy(enabled = false), ctx))
        assertFalse(EditRules.matches(rule.copy(action = RuleAction()), ctx))
        assertFalse(EditRules.matches(rule.copy(conditions = rule.conditions +
            RuleCondition(RuleField.MODEL, RuleOp.EQ, "Canon")), ctx))
    }

    @Test
    fun `按优先级选择第一条命中规则`() {
        val low = EditRule(1L, "低", priority = 1,
            conditions = listOf(RuleCondition(RuleField.ISO, RuleOp.GT, "0")),
            action = RuleAction(recipeId = "fuji"))
        val high = EditRule(2L, "高", priority = 20,
            conditions = listOf(RuleCondition(RuleField.MEAN_LUMA, RuleOp.LT, "0.35")),
            action = RuleAction(recipeId = "night_blue"))
        assertEquals("高", EditRules.select(listOf(low, high), ctx)?.name)
        assertNull(EditRules.select(listOf(high.copy(enabled = false)), ctx))
    }

    @Test
    fun `规则编解码往返与坏数据容错`() {
        val rules = EditRules.defaults()
        val decoded = EditRules.decode(EditRules.encode(rules))
        assertEquals(rules.size, decoded.size)
        assertEquals(rules[0].conditions[0].value, decoded[0].conditions[0].value)
        assertTrue(EditRules.decode("{{{").isEmpty())
    }

    @Test
    fun `预置规则的动作指向真实配方且能命中高感场景`() {
        val ids = com.example.lutdemo.core.params.Recipes.BUILT_IN.map { it.id }
        EditRules.defaults().forEach { assertNotNull(it.action.recipeId); assertTrue(it.action.recipeId in ids) }
        assertNotNull(EditRules.select(EditRules.defaults(), ctx))
    }
}
