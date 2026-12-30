package com.example.lutdemo.core.adjust

import com.example.lutdemo.core.params.DetailAdjustments
import com.example.lutdemo.core.params.FilmEffects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialEffectsTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun red(p: Int) = (p shr 16) and 0xFF
    private fun green(p: Int) = (p shr 8) and 0xFF
    private fun blue(p: Int) = p and 0xFF

    private fun params(
        detail: DetailAdjustments = DetailAdjustments(),
        film: FilmEffects = FilmEffects(),
        radius: Int = 3
    ): SpatialEffects.Params? = SpatialEffects.paramsFor(detail, film, (radius / 0.012f).toFloat())

    private fun solid(width: Int, height: Int, value: Int): IntArray =
        IntArray(width * height) { argb(value, value, value) }

    @Test
    fun neutralReturnsNull() {
        assertNull(SpatialEffects.paramsFor(DetailAdjustments(), FilmEffects(), 1000f))
        // 纯漏光由 ColorGrader 处理，不属于空间滤波
        assertNull(SpatialEffects.paramsFor(DetailAdjustments(), FilmEffects(lightLeak = 50f), 1000f))
        assertNotNull(SpatialEffects.paramsFor(DetailAdjustments(sharpen = 10f), FilmEffects(), 1000f))
    }

    @Test
    fun uniformImageStaysUniformUnderEveryEffect() {
        val width = 24
        val height = 24
        val input = solid(width, height, 120)
        val p = params(
            detail = DetailAdjustments(sharpen = 60f, clarity = 40f, denoise = 50f),
            film = FilmEffects(glow = 50f, softFocus = 30f),
            radius = 2
        )!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val center = output[(height / 2) * width + width / 2]
        assertTrue("均匀画面不应产生光晕或纹理：${red(center)}", red(center) in 118..122)
        assertTrue("绿通道应保持均匀：${green(center)}", green(center) in 118..122)
        assertTrue("蓝通道应保持均匀：${blue(center)}", blue(center) in 118..122)
    }

    @Test
    fun sharpenIncreasesEdgeContrast() {
        val width = 22
        val height = 22
        val input = IntArray(width * height) { i ->
            val x = i % width
            // 柔和过渡的竖向边缘：120 → 160
            if (x < width / 2) argb(120, 120, 120) else argb(160, 160, 160)
        }
        val p = params(detail = DetailAdjustments(sharpen = 100f), radius = 2)!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val row = height / 2
        val left = red(output[row * width + width / 2 - 1])
        val right = red(output[row * width + width / 2])
        assertTrue("暗侧应更暗：$left", left < 120)
        assertTrue("亮侧应更亮：$right", right > 160)
    }

    @Test
    fun denoiseSmoothsNoiseButKeepsFlatColor() {
        val width = 24
        val height = 24
        val input = IntArray(width * height) { i ->
            val v = if (i % 2 == 0) 110 else 130
            argb(v, v, v)
        }
        val p = params(detail = DetailAdjustments(denoise = 100f), radius = 2)!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val center = output[(height / 2) * width + width / 2]
        assertTrue("降噪后应向均值靠拢：${red(center)}", red(center) in 114..125)
    }

    @Test
    fun clarityChangesLocalContrastWithoutChangingMeanMuch() {
        val width = 30
        val height = 30
        // 中心亮块 + 四周暗：清晰度应放大亮暗差异
        val input = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val center = x in 12..17 && y in 12..17
            argb(if (center) 180 else 80, if (center) 180 else 80, if (center) 180 else 80)
        }
        val p = params(detail = DetailAdjustments(clarity = 100f), radius = 4)!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val center = red(output[15 * width + 15])
        val nearBlock = red(output[15 * width + 10])
        assertTrue("中心应更亮：$center", center > 180)
        assertTrue("亮块外沿应更暗：$nearBlock", nearBlock < 80)
    }

    @Test
    fun dehazePositiveDarkensDarkAreasAndLiftsHighlights() {
        val width = 16
        val height = 16
        val input = IntArray(width * height) { i ->
            val half = i % width < width / 2
            argb(if (half) 90 else 200, if (half) 90 else 200, if (half) 90 else 200)
        }
        val p = params(detail = DetailAdjustments(dehaze = 100f), radius = 2)!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val dark = red(output[8 * width + 3])
        val bright = red(output[8 * width + 12])
        assertTrue("暗部应更暗：$dark", dark < 90)
        assertTrue("明暗反差应扩大：${bright - dark}", bright - dark > 80)
    }

    @Test
    fun glowBrightensHighlightArea() {
        val width = 40
        val height = 40
        val input = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val bright = x in 15..24 && y in 15..24
            val v = if (bright) 250 else 100
            argb(v, v, v)
        }
        val p = params(film = FilmEffects(glow = 100f), radius = 3)!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val near = red(output[20 * width + 14])
        assertTrue("暗部靠近高光处应被辉光提亮：$near", near > 100)
        val far = red(output[0])
        assertEquals("远离高光处不应被影响", 100, far)
    }

    @Test
    fun softFocusBlursHardEdge() {
        val width = 20
        val height = 20
        val input = IntArray(width * height) { i ->
            val x = i % width
            argb(if (x < 10) 60 else 200, if (x < 10) 60 else 200, if (x < 10) 60 else 200)
        }
        val p = params(film = FilmEffects(softFocus = 100f), radius = 4)!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val leftEdge = red(output[10 * width + 9])
        val rightEdge = red(output[10 * width + 10])
        assertTrue("硬边应被柔化：$leftEdge", leftEdge > 60)
        assertTrue("另一侧也应被柔化：$rightEdge", rightEdge < 200)
    }

    @Test
    fun chromaShiftsRedAndBlueAtEdges() {
        val width = 201
        val height = 5
        // 蓝色背景上在 x=17..19 画一条红色竖条；右侧 x=20 在色差开启后红通道会从左侧采样到红
        val input = IntArray(width * height) { i ->
            val x = i % width
            if (x in 17..19) argb(220, 60, 20) else argb(20, 60, 220)
        }
        val p = params(film = FilmEffects(chroma = 100f), radius = 2)!!
        val output = SpatialEffects.processArray(input, width, height, p)
        val row = 2
        val orig = input[row * width + 20]
        val shifted = output[row * width + 20]
        assertEquals(20, red(orig))
        assertTrue("x=20 的红通道应从左侧红色采样：${red(shifted)}", red(shifted) > 100)
        assertEquals("绿色通道不参与偏移", green(orig), green(shifted))
    }

    @Test
    fun singleRowAndSingleColumnImagesDoNotCrash() {
        val p = params(
            detail = DetailAdjustments(sharpen = 50f, denoise = 50f, clarity = 50f, dehaze = 50f),
            film = FilmEffects(glow = 50f, softFocus = 50f, chroma = 50f),
            radius = 2
        )!!
        val row = SpatialEffects.processArray(solid(10, 1, 100), 10, 1, p)
        assertEquals(10, row.size)
        val column = SpatialEffects.processArray(solid(1, 10, 100), 1, 10, p)
        assertEquals(10, column.size)
    }
}
