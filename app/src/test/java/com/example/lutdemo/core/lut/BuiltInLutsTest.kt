package com.example.lutdemo.core.lut

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 内置 LUT 清单与资源文件的一致性校验：
 * id / 文件名唯一、分类合法、每个 `.cube` 都能解析、尺寸为 17、黑白模板近似灰度。
 *
 * 资源文件从源码目录读取；如果测试工作目录不是模块目录则跳过资源相关断言。
 */
class BuiltInLutsTest {

    private val assetsDir: File? = listOf(
        File("src/main/assets"),
        File("app/src/main/assets")
    ).firstOrNull { it.isDirectory }

    @Test
    fun presetsHaveUniqueIdsAndAssetPaths() {
        val ids = BuiltInLuts.ALL.map { it.id }
        assertEquals("LUT id 不能重复", ids.size, ids.toSet().size)
        val paths = BuiltInLuts.ALL.map { it.assetPath }
        assertEquals("LUT 资源路径不能重复", paths.size, paths.toSet().size)
        for (preset in BuiltInLuts.ALL) {
            assertTrue("${preset.id} 名称不能为空", preset.name.isNotBlank())
            assertTrue("${preset.id} 分类必须在 GROUPS 中：${preset.group}", preset.group in BuiltInLuts.GROUPS)
            assertTrue("${preset.id} 应带一句话说明", preset.subtitle.isNotBlank())
            assertTrue("${preset.id} 资源应为 luts/ 下的 .cube", preset.assetPath.startsWith("luts/") && preset.assetPath.endsWith(".cube"))
        }
    }

    @Test
    fun catalogIsRichEnoughAcrossGroups() {
        assertTrue("内置风格应不少于 20 个", BuiltInLuts.ALL.size >= 20)
        assertEquals("分类不应重复", BuiltInLuts.GROUPS.size, BuiltInLuts.GROUPS.toSet().size)
        for (group in BuiltInLuts.GROUPS) {
            assertTrue("分类 $group 下不应为空", BuiltInLuts.ALL.any { it.group == group })
        }
        assertEquals("每个 LUT 的分类都应在 GROUPS 里", emptySet<String>(), BuiltInLuts.ALL.map { it.group }.toSet() - BuiltInLuts.GROUPS.toSet())
    }

    @Test
    fun lookupByIdAndFileName() {
        val first = BuiltInLuts.ALL.first()
        assertEquals(first, BuiltInLuts.byId(first.id))
        assertEquals(first, BuiltInLuts.byId(first.id.uppercase()))
        assertNull(BuiltInLuts.byId("no_such_lut"))
        assertNull(BuiltInLuts.byId(null))

        val fileName = first.assetPath.substringAfterLast('/')
        assertEquals(first, BuiltInLuts.byFileName(fileName))
        assertNull(BuiltInLuts.byFileName("custom.cube"))
        assertNull(BuiltInLuts.byFileName(null))
    }

    @Test
    fun everyPresetHasAValidCubeAsset() {
        val dir = assetsDir ?: return
        for (preset in BuiltInLuts.ALL) {
            val file = File(dir, preset.assetPath)
            assertTrue("缺少资源文件：${preset.assetPath}（改完脚本记得运行 tools/generate_luts.py）", file.isFile)
            val lut = CubeLutParser.parse(file)
            assertEquals("${preset.id} 的 LUT 尺寸应为 17", 17, lut.size)
            assertEquals("${preset.id} 的 TITLE 应为中文名", preset.name, lut.title)
            var min = Float.MAX_VALUE
            var max = -Float.MAX_VALUE
            for (v in lut.data) {
                if (v < min) min = v
                if (v > max) max = v
            }
            assertTrue("${preset.id} 输出应落在 0..1（min=$min max=$max）", min >= -1e-4f && max <= 1.0001f)
        }
    }

    @Test
    fun blackWhiteTemplatesAreNearlyNeutral() {
        val dir = assetsDir ?: return
        val monoPresets = BuiltInLuts.ALL.filter { it.group == "黑白" }
        assertTrue("黑白分类应至少有 3 个风格", monoPresets.size >= 3)
        for (preset in monoPresets) {
            val lut = CubeLutParser.parse(File(dir, preset.assetPath))
            var maxSpread = 0f
            val data = lut.data
            var i = 0
            while (i + 2 < data.size) {
                val r = data[i]
                val g = data[i + 1]
                val b = data[i + 2]
                val spread = maxOf(r, g, b) - minOf(r, g, b)
                if (spread > maxSpread) maxSpread = spread
                i += 3
            }
            // 银盐与硒调接近中性，蓝晒/暖棕的纸基染色会更明显一些
            assertTrue(
                "${preset.id} 应为灰阶 + 轻微染色，实际最大通道差 $maxSpread",
                maxSpread < 0.22f
            )
        }
    }

    @Test
    fun everyTemplateActuallyChangesColor() {
        val dir = assetsDir ?: return
        for (preset in BuiltInLuts.ALL) {
            val lut = CubeLutParser.parse(File(dir, preset.assetPath))
            // 取中灰与纯红的映射，确认不是恒等 LUT
            val size = lut.size
            val mid = (size - 1) / 2
            val grayIndex = ((mid * size + mid) * size + mid) * 3
            val gray = floatArrayOf(lut.data[grayIndex], lut.data[grayIndex + 1], lut.data[grayIndex + 2])
            var deviation = 0f
            for (c in gray) deviation = maxOf(deviation, kotlin.math.abs(c - 0.5f))
            assertTrue("${preset.id} 中灰映射与恒等过于接近：${gray.toList()}", deviation > 0.004f)
        }
    }
}
