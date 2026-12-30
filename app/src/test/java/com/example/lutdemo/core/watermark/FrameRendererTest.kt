package com.example.lutdemo.core.watermark

import com.example.lutdemo.core.params.FrameConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRendererTest {

    @Test
    fun disabledFrameReturnsNullLayout() {
        assertNull(FrameRenderer.layout(1000, 800, FrameConfig(enabled = false)))
    }

    @Test
    fun layoutAddsBorderOnAllSidesAndBottomCaption() {
        val config = FrameConfig(enabled = true, borderPercent = 4f, caption = true, captionPercent = 8f)
        val layout = FrameRenderer.layout(1000, 800, config)!!
        // 短边 800：边框 = 4% = 32px；底部额外留白 = 8% = 64px
        assertEquals(32, layout.border)
        assertEquals(64, layout.bottomExtra)
        assertEquals(1000 + 64, layout.width)
        assertEquals(800 + 64 + 64, layout.height)
    }

    @Test
    fun layoutWithoutCaptionOnlyAddsSymmetricBorder() {
        val config = FrameConfig(enabled = true, borderPercent = 5f, caption = false)
        val layout = FrameRenderer.layout(600, 400, config)!!
        // 短边 400：5% = 20px
        assertEquals(20, layout.border)
        assertEquals(0, layout.bottomExtra)
        assertEquals(640, layout.width)
        assertEquals(440, layout.height)
    }

    @Test
    fun layoutClampsExtremePercentages() {
        val config = FrameConfig(enabled = true, borderPercent = 90f, caption = true, captionPercent = 99f)
        val layout = FrameRenderer.layout(100, 100, config)!!
        assertEquals(20, layout.border)
        assertEquals(20, layout.bottomExtra)
    }

    @Test
    fun zeroSizeReturnsNullLayout() {
        assertNull(FrameRenderer.layout(0, 100, FrameConfig(enabled = true)))
    }
}
