package com.example.lutdemo.core.params

import com.example.lutdemo.core.lut.BuiltInLuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内置风格配方校验：id 唯一、LUT 引用有效、可序列化、确实含有调色改动。
 */
class RecipesTest {

    @Test
    fun recipesHaveUniqueIds() {
        val ids = Recipes.BUILT_IN.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun lutIdsReferenceBuiltInLuts() {
        val validLutIds = BuiltInLuts.ALL.map { it.id }.toSet()
        for (recipe in Recipes.BUILT_IN) {
            val lutId = recipe.lutId ?: continue
            assertTrue("配方 ${recipe.id} 引用了未知 LUT：$lutId", lutId in validLutIds)
        }
    }

    @Test
    fun everyRecipeHasVisibleEdits() {
        for (recipe in Recipes.BUILT_IN) {
            val params = recipe.params.copy(lutPath = recipe.lutId)
            assertFalse("配方 ${recipe.id} 不应是空配方", params.hasNoColorEdits)
            assertTrue("配方 ${recipe.name} 名称不能为空", recipe.name.isNotBlank())
            assertTrue("配方 ${recipe.id} 应带说明", recipe.subtitle.isNotBlank())
        }
    }

    @Test
    fun recipesRoundTripThroughPresetStore() {
        for (recipe in Recipes.BUILT_IN) {
            val decoded = PresetStore.decode(PresetStore.encode(recipe.params))
            assertEquals("配方 ${recipe.id} 序列化往返应一致", recipe.params, decoded)
        }
    }

    @Test
    fun recipeCurvesAreValid() {
        for (recipe in Recipes.BUILT_IN) {
            for (channel in CurveChannel.entries) {
                val points = recipe.params.toneCurve.points(channel)
                assertTrue(points.size >= 2)
                assertTrue(points.size <= ToneCurve.MAX_POINTS)
                assertEquals(0f, points.first().x, 0f)
                assertEquals(1f, points.last().x, 0f)
                for (i in 0 until points.size - 1) {
                    assertTrue("配方 ${recipe.id} 曲线 x 必须递增", points[i].x < points[i + 1].x)
                    assertTrue(points[i].y in 0f..1f && points[i + 1].y in 0f..1f)
                }
            }
        }
    }

    @Test
    fun byIdFindsRecipes() {
        assertEquals("fuji", Recipes.byId("fuji")?.id)
        assertEquals(null, Recipes.byId("missing"))
    }
}
