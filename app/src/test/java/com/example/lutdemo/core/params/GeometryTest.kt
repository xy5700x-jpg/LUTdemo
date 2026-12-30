package com.example.lutdemo.core.params

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {

    @Test
    fun defaultGeometryIsIdentity() {
        val geometry = Geometry()
        assertTrue(geometry.isIdentity)
        assertFalse(geometry.hasCropOrWarp)
        assertNull(geometry.normalized().crop)
    }

    @Test
    fun cropSanitizedKeepsValidRect() {
        val crop = CropRect(0.1f, 0.2f, 0.7f, 0.9f).sanitized()
        assertEquals(0.1f, crop.left, 1e-4f)
        assertEquals(0.2f, crop.top, 1e-4f)
        assertEquals(0.7f, crop.right, 1e-4f)
        assertEquals(0.9f, crop.bottom, 1e-4f)
        assertTrue(crop.isValid)
    }

    @Test
    fun cropSanitizedFixesInvertedAndTinyRect() {
        val crop = CropRect(0.8f, 0.9f, 0.2f, 0.1f).sanitized()
        assertTrue(crop.isValid)
        assertTrue(crop.right > crop.left)
        assertTrue(crop.bottom > crop.top)
    }

    @Test
    fun cropWithAspectProducesTargetPixelRatio() {
        val crop = CropRect(0f, 0f, 1f, 1f).withAspect(1f, 4000, 3000)
        val pixelW = (crop.right - crop.left) * 4000
        val pixelH = (crop.bottom - crop.top) * 3000
        assertEquals(1f, pixelW / pixelH, 0.02f)
        assertTrue(crop.isValid)
    }

    @Test
    fun cropWithAspectStaysInsideImage() {
        val crop = CropRect(0.5f, 0.5f, 0.9f, 0.9f).withAspect(16f / 9f, 4000, 3000)
        assertTrue(crop.left >= 0f)
        assertTrue(crop.top >= 0f)
        assertTrue(crop.right <= 1f)
        assertTrue(crop.bottom <= 1f)
        assertTrue(crop.isValid)
    }

    @Test
    fun fullFrameCropNormalizesToNull() {
        val geometry = Geometry(crop = CropRect(0f, 0f, 1f, 1f)).normalized()
        assertNull(geometry.crop)
        assertTrue(geometry.isIdentity)
    }

    @Test
    fun warpAndStraightenBrokeIdentity() {
        assertFalse(Geometry(straighten = 10f).isIdentity)
        assertTrue(Geometry(straighten = 10f).hasCropOrWarp)
        assertFalse(Geometry(perspectiveV = 20f).isIdentity)
        assertFalse(Geometry(perspectiveH = 20f).isIdentity)
        assertFalse(Geometry(crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f)).isIdentity)
        assertFalse(Geometry(crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f)).hasCropOrWarp.not())
    }

    @Test
    fun normalizedClampsOutOfRangeValues() {
        val geometry = Geometry(straighten = 100f, perspectiveV = -300f, perspectiveH = 300f, rotation = -90).normalized()
        assertEquals(45f, geometry.straighten, 1e-4f)
        assertEquals(-100f, geometry.perspectiveV, 1e-4f)
        assertEquals(100f, geometry.perspectiveH, 1e-4f)
        assertEquals(270, geometry.rotation)
        assertNotNull(geometry)
    }
}
