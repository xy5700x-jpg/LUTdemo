package com.example.lutdemo.core.params

import com.example.lutdemo.core.watermark.WatermarkConfig
import com.example.lutdemo.core.watermark.WatermarkMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「是否有任何编辑」判定测试：导出时原图无损复制依赖这个判断，宁可偏保守（判为非空）
 * 也不能把有编辑的图当原图直接复制。
 */
class EditParamsIdentityTest {

    @Test
    fun defaultParamsAreIdentity() {
        assertTrue(EditParams().isIdentity)
    }

    @Test
    fun colorEditsAreNotIdentity() {
        assertFalse(EditParams(lutPath = "a.cube").isIdentity)
        // LUT 强度为 0 相当于没启用 LUT
        assertTrue(EditParams(lutPath = "a.cube", lutStrength = 0f).isIdentity)
        assertFalse(EditParams(adjustments = Adjustments(exposure = 1f)).isIdentity)
        assertFalse(EditParams(adjustments = Adjustments(grain = 5f)).isIdentity)
        assertFalse(
            EditParams(
                toneCurve = ToneCurve(
                    master = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.6f), CurvePoint(1f, 1f))
                )
            ).isIdentity
        )
        assertFalse(
            EditParams(hsl = HslAdjustments(red = HslBand(saturation = 5f))).isIdentity
        )
        assertFalse(
            EditParams(
                colorGrading = ColorGrading(shadows = SplitTone(200f, 10f))
            ).isIdentity
        )
        assertFalse(EditParams(detail = DetailAdjustments(sharpen = 10f)).isIdentity)
        assertFalse(EditParams(film = FilmEffects(glow = 10f)).isIdentity)
        assertFalse(EditParams(film = FilmEffects(lightLeak = 10f)).isIdentity)
        assertFalse(
            EditParams(
                localMasks = listOf(
                    LocalMask(
                        id = 1L,
                        adjustments = LocalAdjustments(exposure = 5f)
                    )
                )
            ).isIdentity
        )
    }

    @Test
    fun pixelGeometryFrameWatermarkHealAreNotIdentity() {
        assertFalse(
            EditParams(geometry = Geometry(rotation = 90)).isIdentity
        )
        assertFalse(
            EditParams(
                geometry = Geometry(crop = CropRect(left = 0.1f, top = 0.1f, right = 0.9f, bottom = 0.9f))
            ).isIdentity
        )
        assertFalse(EditParams(frame = FrameConfig(enabled = true)).isIdentity)
        assertFalse(
            EditParams(watermark = WatermarkConfig(mode = WatermarkMode.CUSTOM, text = "hello")).isIdentity
        )
        // 空文字的自定义水印实际不会画任何东西
        assertTrue(
            EditParams(watermark = WatermarkConfig(mode = WatermarkMode.CUSTOM, text = "  ")).isIdentity
        )
        assertFalse(
            EditParams(watermark = WatermarkConfig(mode = WatermarkMode.EXIF)).isIdentity
        )
        assertFalse(
            EditParams(healSpots = listOf(HealSpot(u = 0.5f, v = 0.5f))).isIdentity
        )
        // 无效的局部蒙版（无笔触的画笔）不算编辑
        assertTrue(
            EditParams(
                localMasks = listOf(
                    LocalMask(id = 1L, type = MaskType.BRUSH, adjustments = LocalAdjustments(exposure = 5f))
                )
            ).isIdentity
        )
    }
}
