package com.example.lutdemo.core.ai

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.BrushStamp
import com.example.lutdemo.core.params.CropRect
import com.example.lutdemo.core.params.CurvePoint
import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.EditParams
import com.example.lutdemo.core.params.FilmEffects
import com.example.lutdemo.core.params.FrameConfig
import com.example.lutdemo.core.params.HslAdjustments
import com.example.lutdemo.core.params.HslBand
import com.example.lutdemo.core.params.LayerMode
import com.example.lutdemo.core.params.LensCorrection
import com.example.lutdemo.core.params.LocalAdjustments
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskType
import com.example.lutdemo.core.params.OverlayConfig
import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiApplyTest {

    private val base = EditParams(
        adjustments = Adjustments(exposure = 30f),
        detail = DetailAdjustments(sharpen = 20f),
        film = FilmEffects(glow = 10f),
        frame = FrameConfig(enabled = true),
        watermark = WatermarkConfig(mode = WatermarkMode.CUSTOM, text = "keep me"),
        lens = LensCorrection(distortion = 12f),
        overlay = OverlayConfig(imagePath = "/tmp/overlay.png", mode = LayerMode.SOFT_LIGHT),
        localMasks = listOf(
            LocalMask(
                id = 1L, type = MaskType.BRUSH, name = "用户蒙版",
                stamps = listOf(BrushStamp()), adjustments = LocalAdjustments(exposure = 5f)
            )
        )
    )

    private val variant = AiVariant(
        name = "胶片氛围",
        scene = "夜景",
        summary = "压高光",
        lutId = "cinestill_800t",
        lutStrength = 0.7f,
        adjustments = Adjustments(exposure = -5f, highlights = -20f, grain = 12f),
        curve = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.55f), CurvePoint(1f, 1f)),
        hsl = HslAdjustments().copy(blue = HslBand(saturation = 20f)),
        detail = DetailAdjustments(clarity = 8f),
        film = FilmEffects(lightLeak = 9f),
        straighten = 2.5f,
        crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f),
        subject = AiSubjectHint(
            left = 0.2f, top = 0.2f, right = 0.8f, bottom = 0.9f,
            invert = true, label = "人物",
            adjustments = LocalAdjustments(exposure = 15f, saturation = 6f)
        )
    )

    @Test
    fun `方案覆盖颜色类参数并保留用户配置`() {
        val out = AiApply.build(variant, base, "/data/luts/cinestill_800t.cube", 7L)
        val p = out.params
        assertEquals("/data/luts/cinestill_800t.cube", p.lutPath)
        assertEquals(0.7f, p.lutStrength, 1e-4f)
        assertEquals(-5f, p.adjustments.exposure, 1e-4f)
        assertEquals(-20f, p.adjustments.highlights, 1e-4f)
        assertEquals(12f, p.adjustments.grain, 1e-4f)
        assertEquals(3, p.toneCurve.master.size)
        assertEquals(20f, p.hsl.blue.saturation, 1e-4f)
        assertEquals(8f, p.detail.clarity, 1e-4f)
        assertEquals(9f, p.film.lightLeak, 1e-4f)
        // 非颜色项保留
        assertEquals("keep me", p.watermark.text)
        assertTrue(p.frame.enabled)
        assertEquals(12f, p.lens.distortion, 1e-4f)
        assertEquals("/tmp/overlay.png", p.overlay.imagePath)
        assertTrue(p.healSpots.isEmpty())
    }

    @Test
    fun `方案写入几何与主体径向蒙版`() {
        val out = AiApply.build(variant, base, null, 7L)
        val p = out.params
        assertEquals(8L, out.nextMaskId)
        assertEquals(0.1f, p.geometry.crop!!.left, 1e-4f)
        assertEquals(2.5f, p.geometry.straighten, 1e-4f)
        assertEquals(2, p.localMasks.size)
        val mask = p.localMasks[1]
        assertEquals(7L, mask.id)
        assertEquals(MaskType.RADIAL, mask.type)
        assertEquals("AI 人物", mask.name)
        assertEquals(0.5f, mask.centerU, 1e-4f)
        assertEquals(0.55f, mask.centerV, 1e-4f)
        assertEquals(0.39f, mask.radiusU, 1e-4f)
        assertTrue(mask.invert)
        assertEquals(15f, mask.adjustments.exposure, 1e-4f)
        assertTrue(mask.isEffective)
    }

    @Test
    fun `无效或中性主体不产生蒙版`() {
        val none = AiApply.build(variant.copy(subject = null), base, null, 7L)
        assertEquals(1, none.params.localMasks.size)
        assertEquals(7L, none.nextMaskId)
        val neutral = AiApply.build(
            variant.copy(subject = AiSubjectHint(adjustments = LocalAdjustments())), base, null, 7L
        )
        assertEquals(1, neutral.params.localMasks.size)
    }

    @Test
    fun `全幅裁剪或零拉直不改变几何`() {
        val out = AiApply.build(
            variant.copy(crop = CropRect(0f, 0f, 1f, 1f), straighten = 0f), base, null, 7L
        )
        assertTrue(out.params.geometry.crop == null || out.params.geometry.crop!!.isFullFrame)
        assertEquals(0f, out.params.geometry.straighten, 1e-4f)
    }

    @Test
    fun `强度 0 与 1 分别回到基态与目标态`() {
        val target = AiApply.build(variant, base, null, 7L).params
        assertEquals(base, AiApply.blend(base, target, 0f))
        assertEquals(target, AiApply.blend(base, target, 1f))
    }

    @Test
    fun `强度插值数值类参数 结构项过半才生效`() {
        val target = AiApply.build(variant, base, "/tmp/lut.cube", 7L).params
        val half = AiApply.blend(base, target, 0.5f)
        assertEquals(12.5f, half.adjustments.exposure, 1e-3f) // 30 → -5 的中点
        assertEquals(-10f, half.adjustments.highlights, 1e-3f) // 0 → -20 的中点
        assertEquals(10f, half.detail.sharpen, 1e-3f)          // 20 → 0 的中点
        assertEquals(base.localMasks, half.localMasks)
        assertEquals(base.lutPath, half.lutPath)
        assertEquals(base.geometry, half.geometry)
        val strong = AiApply.blend(base, target, 0.75f)
        assertEquals(target.localMasks, strong.localMasks)
        assertEquals("/tmp/lut.cube", strong.lutPath)
        assertEquals(target.geometry, strong.geometry)
    }

    @Test
    fun `曲线按强度平滑混合且不越界`() {
        val target = AiApply.build(variant, base, null, 7L).params
        for (t in listOf(0.1f, 0.3f, 0.5f, 0.9f)) {
            val p = AiApply.blend(base, target, t)
            p.toneCurve.master.forEach { point ->
                assertTrue(point.y in 0f..1f)
                assertTrue(point.x in 0f..1f)
            }
            assertFalse(p.toneCurve.master.isEmpty())
        }
    }
}
