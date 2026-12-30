package com.example.lutdemo.core.params

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetPackageTest {

    @Test
    fun packAndUnpackRoundTripsPresetAndLut() {
        val params = EditParams(
            lutPath = "/data/luts/fuji.cube",
            adjustments = Adjustments(exposure = 12f, contrast = 8f),
            detail = DetailAdjustments(sharpen = 20f, clarity = 5f),
            film = FilmEffects(glow = 30f),
            frame = FrameConfig(enabled = true),
            localMasks = listOf(
                LocalMask(id = 1, type = MaskType.RADIAL, adjustments = LocalAdjustments(exposure = 30f))
            ),
            healSpots = listOf(HealSpot(u = 0.2f, v = 0.3f, sourceU = 0.4f, sourceV = 0.3f))
        )
        val lutBytes = "LUT_3D_SIZE 2\n0 0 0\n1 0 0\n".toByteArray()
        val packed = PresetPackage.pack(params, "fuji.cube", lutBytes)
        val unpacked = PresetPackage.unpack(packed)
        assertEquals(params, unpacked.params)
        assertEquals("fuji.cube", unpacked.lutName)
        assertArrayEquals(lutBytes, unpacked.lutBytes)
    }

    @Test
    fun packWithoutLutProducesPresetOnly() {
        val params = EditParams(adjustments = Adjustments(saturation = -30f))
        val unpacked = PresetPackage.unpack(PresetPackage.pack(params))
        assertEquals(params, unpacked.params)
        assertNull(unpacked.lutName)
        assertNull(unpacked.lutBytes)
    }

    @Test
    fun lutNameIsSanitizedInsideZip() {
        val packed = PresetPackage.pack(EditParams(), "../../evil", byteArrayOf(1, 2, 3))
        val unpacked = PresetPackage.unpack(packed)
        assertEquals("evil.cube", unpacked.lutName)
        assertArrayEquals(byteArrayOf(1, 2, 3), unpacked.lutBytes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unpackRejectsNonPresetBytes() {
        PresetPackage.unpack("not a zip".toByteArray())
    }

    @Test
    fun snapshotsEncodeDecodeRoundTrip() {
        val list = listOf(
            Snapshot("快照 1", 1700000000000L, EditParams(adjustments = Adjustments(exposure = 10f))),
            Snapshot("快照 2", 1700000001000L, EditParams(detail = DetailAdjustments(denoise = 40f)))
        )
        val decoded = SnapshotStore.decode(SnapshotStore.encode(list))
        assertEquals(list, decoded)
    }

    @Test
    fun snapshotDecodeHandlesCorruptText() {
        assertTrue(SnapshotStore.decode("{oops").isEmpty())
    }

    @Test
    fun draftEncodeDecodeRoundTrip() {
        val draft = Draft(
            imageUri = "content://media/picker/1",
            params = EditParams(
                film = FilmEffects(softFocus = 20f),
                frame = FrameConfig(enabled = true, captionPercent = 6f),
                geometry = Geometry(crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f), straighten = 3f)
            ),
            savedAt = 1700000000000L
        )
        val decoded = DraftStore.decode(DraftStore.encode(draft))
        assertNotNull(decoded)
        assertEquals(draft, decoded)
    }

    @Test
    fun draftDecodeHandlesGarbage() {
        assertNull(DraftStore.decode("not json"))
    }
}
