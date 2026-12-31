package com.example.lutdemo.core.params

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StoresTest {

    @Test
    fun recentStoreRoundTrip() {
        val item = RecentEdit(
            uri = "content://media/external/images/1",
            name = "DSC001.ARW",
            editedAt = 123456789L,
            params = EditParams(
                adjustments = Adjustments(exposure = 25f, temperature = -10f),
                lens = LensCorrection(distortion = 15f),
                localMasks = listOf(
                    LocalMask(
                        type = MaskType.BRUSH,
                        stamps = listOf(BrushStamp(u = 0.3f, v = 0.4f, hardness = 0.7f)),
                        eraseStamps = listOf(BrushStamp(u = 0.5f, v = 0.5f)),
                        density = 0.8f
                    )
                )
            )
        )
        val decoded = RecentStore.decode(RecentStore.encode(listOf(item)))
        assertEquals(1, decoded.size)
        assertEquals(item, decoded[0])
    }

    @Test
    fun recentUpsertDeduplicatesAndCaps() {
        var list = emptyList<RecentEdit>()
        for (i in 1..12) {
            list = RecentStore.upsert(list, RecentEdit("uri://$i", "img$i", i.toLong()))
        }
        assertEquals(RecentStore.MAX_ITEMS, list.size)
        // 最新的在最前
        assertEquals("uri://12", list[0].uri)
        // 再次插入已存在的 uri：去重置顶，数量不变
        list = RecentStore.upsert(list, RecentEdit("uri://12", "img12-new", 999L))
        assertEquals(RecentStore.MAX_ITEMS, list.size)
        assertEquals("img12-new", list[0].name)
        assertEquals(1, list.count { it.uri == "uri://12" })
    }

    @Test
    fun recentStoreFileRoundTrip() {
        val file = File.createTempFile("recent", ".json").apply { deleteOnExit() }
        RecentStore.save(file, listOf(RecentEdit("u", "n", 1L)))
        assertEquals(1, RecentStore.load(file).size)
        // 损坏文件返回空列表而不崩溃
        file.writeText("{ not json")
        assertTrue(RecentStore.load(file).isEmpty())
    }

    @Test
    fun presetPrefsToggleAndRecent() {
        var prefs = PresetPrefs()
        prefs = prefs.toggleFavorite("portra400")
        assertTrue("portra400" in prefs.favoriteLutIds)
        prefs = prefs.toggleFavorite("portra400")
        assertTrue("portra400" !in prefs.favoriteLutIds)

        prefs = prefs.touchRecent("a").touchRecent("b").touchRecent("a")
        assertEquals(listOf("a", "b"), prefs.recentLutIds)
        // 超出上限截断
        for (i in 0 until 20) prefs = prefs.touchRecent("id$i")
        assertEquals(12, prefs.recentLutIds.size)
    }

    @Test
    fun presetPrefsSerializationRoundTrip() {
        val prefs = PresetPrefs(favoriteLutIds = listOf("a", "b"), recentLutIds = listOf("c"))
        assertEquals(prefs, PresetPrefsStore.decode(PresetPrefsStore.encode(prefs)))
        // 兼容旧版 / 损坏内容
        assertEquals(PresetPrefs(), PresetPrefsStore.decode("{}"))
        assertEquals(PresetPrefs(), PresetPrefsStore.decode("not json"))
    }
}
