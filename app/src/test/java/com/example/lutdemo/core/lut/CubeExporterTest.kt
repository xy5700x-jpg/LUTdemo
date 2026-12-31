package com.example.lutdemo.core.lut

import com.example.lutdemo.core.params.EditParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CubeExporterTest {

    /** 解析 .cube 文本里的数据行（跳过 TITLE / LUT_3D_SIZE / DOMAIN / 注释） */
    private fun dataLines(text: String): List<Triple<Float, Float, Float>> =
        text.lines().map { it.trim() }
            .filter { it.isNotEmpty() && it[0].isDigit() }
            .map { line ->
                val parts = line.split(Regex("\\s+"))
                Triple(parts[0].toFloat(), parts[1].toFloat(), parts[2].toFloat())
            }

    @Test
    fun identityParamsProduceIdentityLut() {
        val text = CubeExporter.export(EditParams(), null, title = "test", size = 5)
        assertTrue(text.contains("LUT_3D_SIZE 5"))
        assertTrue(text.contains("TITLE \"test\""))
        val lines = dataLines(text)
        assertEquals("应有 5³ = 125 行数据", 125, lines.size)
        // 顺序：R 变化最快，其次 G，最后 B
        var idx = 0
        for (b in 0 until 5) {
            for (g in 0 until 5) {
                for (r in 0 until 5) {
                    val line = lines[idx++]
                    assertEquals(r / 4f, line.first, 0.0002f)
                    assertEquals(g / 4f, line.second, 0.0002f)
                    assertEquals(b / 4f, line.third, 0.0002f)
                }
            }
        }
    }

    @Test
    fun exposureRaisesOutputValues() {
        val params = EditParams(adjustments = com.example.lutdemo.core.params.Adjustments(exposure = 50f))
        val text = CubeExporter.export(params, null, size = 3)
        val lines = dataLines(text)
        // 取中灰格点（1,1,1），索引 = b*n²+g*n+r = 1*9+1*3+1 = 13
        val mid = lines[13]
        assertTrue("正曝光应提亮中灰，实际 $mid", mid.first > 0.5f && mid.second > 0.5f && mid.third > 0.5f)
    }

    @Test
    fun spatialEffectsAreIgnored() {
        // 颗粒 / 暗角 / 漏光 / 局部蒙版不能进入 LUT，导出结果应与无这些参数时一致
        val a = CubeExporter.export(EditParams(), null, size = 3)
        val b = CubeExporter.export(
            EditParams(
                adjustments = com.example.lutdemo.core.params.Adjustments(grain = 80f, vignette = 60f),
                film = com.example.lutdemo.core.params.FilmEffects(lightLeak = 50f)
            ),
            null,
            size = 3
        )
        assertEquals(dataLines(a), dataLines(b))
    }

    @Test
    fun titleIsSanitized() {
        val text = CubeExporter.export(EditParams(), null, title = "bad\"title\nline", size = 2)
        val titleLine = text.lines().first { it.startsWith("TITLE") }
        assertEquals("TITLE \"bad title line\"", titleLine)
    }
}
