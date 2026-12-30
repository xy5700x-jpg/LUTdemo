package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.IDENTITY_CURVE_POINTS
import com.example.lutdemo.core.params.ToneCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 曲线数学与 ToneCurve 数据模型测试。
 */
class CurveMathTest {

    @Test
    fun identityTableMapsInputToItself() {
        val table = CurveMath.table(IDENTITY_CURVE_POINTS)
        for (i in 0..255) {
            assertEquals(i / 255f, table[i], 1e-4f)
        }
        assertTrue(CurveMath.isIdentity(table))
    }

    @Test
    fun midPointLiftsCurve() {
        val points = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.8f), CurvePoint(1f, 1f))
        val table = CurveMath.table(points)
        assertEquals(0.8f, CurveMath.sample(table, 0.5f), 0.02f)
        assertTrue(CurveMath.sample(table, 0.25f) > 0.25f)
        assertTrue(CurveMath.sample(table, 0.75f) > 0.75f)
    }

    @Test
    fun curveIsMonotonicWithoutOvershoot() {
        val points = listOf(
            CurvePoint(0f, 0f), CurvePoint(0.2f, 0.25f),
            CurvePoint(0.6f, 0.55f), CurvePoint(1f, 1f)
        )
        val table = CurveMath.table(points)
        for (i in 0 until 255) {
            assertTrue("输出出现回退：i=$i", table[i + 1] >= table[i] - 1e-5f)
            assertTrue(table[i] in 0f..1f)
        }
    }

    @Test
    fun SCurvePushesContrast() {
        val points = listOf(
            CurvePoint(0f, 0f), CurvePoint(0.25f, 0.15f),
            CurvePoint(0.75f, 0.85f), CurvePoint(1f, 1f)
        )
        val table = CurveMath.table(points)
        assertTrue(CurveMath.sample(table, 0.25f) < 0.25f)
        assertTrue(CurveMath.sample(table, 0.75f) > 0.75f)
    }

    @Test
    fun sanitizeSortsAndFixesEndpoints() {
        val raw = listOf(
            CurvePoint(0.7f, 0.9f), CurvePoint(0.1f, 0.2f), CurvePoint(0.1f, 0.3f), CurvePoint(1.5f, 1.2f)
        )
        val cleaned = ToneCurve.sanitize(raw)
        assertEquals(0f, cleaned.first().x, 0f)
        assertEquals(1f, cleaned.last().x, 0f)
        for (i in 0 until cleaned.size - 1) {
            assertTrue(cleaned[i].x < cleaned[i + 1].x)
            assertTrue(cleaned[i].y in 0f..1f)
        }
        // x 重合的点合并后保留最后一个（y=0.3），首点 x 被修正为 0
        assertEquals(3, cleaned.size)
        assertEquals(0.3f, cleaned.first().y, 1e-4f)
    }

    @Test
    fun sanitizeLimitsPointCount() {
        val raw = (0..20).map { CurvePoint(it / 20f, it / 20f) }
        val cleaned = ToneCurve.sanitize(raw)
        assertEquals(ToneCurve.MAX_POINTS, cleaned.size)
        assertEquals(0f, cleaned.first().x, 0f)
        assertEquals(1f, cleaned.last().x, 0f)
    }

    @Test
    fun withPointsOnlyAffectsSelectedChannel() {
        val lifted = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.7f), CurvePoint(1f, 1f))
        val curve = ToneCurve().withPoints(com.example.lutdemo.core.params.CurveChannel.RED, lifted)
        assertFalse(curve.isIdentity)
        assertTrue(curve.hasChannelCurves)
        assertTrue(CurveMath.isIdentity(CurveMath.table(curve.master)))
        assertEquals(lifted, curve.points(com.example.lutdemo.core.params.CurveChannel.RED))
    }

    @Test
    fun resetRestoresIdentity() {
        val lifted = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.7f), CurvePoint(1f, 1f))
        val curve = ToneCurve().withPoints(com.example.lutdemo.core.params.CurveChannel.RGB, lifted)
        assertFalse(curve.isIdentity)
        assertTrue(curve.reset(com.example.lutdemo.core.params.CurveChannel.RGB).isIdentity)
    }
}
