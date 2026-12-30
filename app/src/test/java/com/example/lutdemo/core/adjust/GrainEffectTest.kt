package com.example.lutdemo.core.adjust

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胶片颗粒测试：确定性、范围、透明度保留。
 */
class GrainEffectTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun noiseIsDeterministicAndInRange() {
        for (y in 0..40) {
            for (x in 0..40) {
                val n1 = GrainEffect.noise(x, y)
                val n2 = GrainEffect.noise(x, y)
                assertEquals(n1, n2, 0f)
                assertTrue(n1 in -1f..1f)
            }
        }
        assertNotEquals(GrainEffect.noise(0, 0), GrainEffect.noise(1, 0))
    }

    @Test
    fun zeroAmountIsNoOp() {
        val pixels = IntArray(64) { argb(120, 130, 140) }
        val before = pixels.copyOf()
        GrainEffect.apply(pixels, width = 8, rows = 8, yOffset = 0, fullHeight = 8, amount = 0f, sizePercent = 35f)
        assertArrayEquals(before, pixels)
    }

    @Test
    fun grainIsDeterministicAndChangesPixels() {
        val template = IntArray(64) { argb(120, 130, 140) }
        val a = template.copyOf()
        val b = template.copyOf()
        GrainEffect.apply(a, 8, 8, 0, 8, 50f, 35f)
        GrainEffect.apply(b, 8, 8, 0, 8, 50f, 35f)
        assertArrayEquals("同一参数两次结果必须一致", a, b)
        assertTrue("颗粒应至少改动一部分像素", template.anyIndexed { i, v -> a[i] != v })
    }

    @Test
    fun grainPreservesAlphaAndChannelRange() {
        val pixels = IntArray(64) { i -> argb(10 + i, 20 + i, 30 + i, a = 0x80) }
        GrainEffect.apply(pixels, 8, 8, 0, 8, 100f, 100f)
        for (p in pixels) {
            assertEquals(0x80, (p ushr 24) and 0xFF)
            assertTrue(((p shr 16) and 0xFF) in 0..255)
            assertTrue(((p shr 8) and 0xFF) in 0..255)
            assertTrue((p and 0xFF) in 0..255)
        }
    }

    @Test
    fun bandProcessingMatchesFullImage() {
        val width = 20
        val height = 12
        val template = IntArray(width * height) { i -> argb((i * 7) % 256, (i * 13) % 256, (i * 29) % 256) }
        val full = template.copyOf()
        GrainEffect.apply(full, width, height, 0, height, 70f, 50f)

        val banded = template.copyOf()
        // 分两条带处理：第二条带带 yOffset = 6
        val bandHeight = 6
        val first = banded.copyOfRange(0, width * bandHeight)
        GrainEffect.apply(first, width, bandHeight, 0, height, 70f, 50f)
        System.arraycopy(first, 0, banded, 0, first.size)
        val second = banded.copyOfRange(width * bandHeight, width * height)
        GrainEffect.apply(second, width, bandHeight, bandHeight, height, 70f, 50f)
        System.arraycopy(second, 0, banded, width * bandHeight, second.size)

        assertArrayEquals("分条处理结果应与整图一致（依赖全局 yOffset）", full, banded)
    }

    private inline fun IntArray.anyIndexed(predicate: (Int, Int) -> Boolean): Boolean {
        for (i in indices) if (predicate(i, this[i])) return true
        return false
    }
}
