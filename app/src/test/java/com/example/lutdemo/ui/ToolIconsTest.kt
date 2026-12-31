package com.example.lutdemo.ui

import com.example.lutdemo.ui.components.icon
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工具分页图标映射：16 个工具全部有图标（v3.4 图标化），
 * 图标矢量非空、标签不重复。纯 JVM 可跑（ImageVector 为纯 Kotlin 矢量构建）。
 */
class ToolIconsTest {

    @Test
    fun `every tool has a non-null icon`() {
        EditorTool.entries.forEach { tool ->
            assertNotNull("工具 ${tool.name} 缺少图标", tool.icon())
        }
    }

    @Test
    fun `tool labels are unique and non-blank`() {
        val labels = EditorTool.entries.map { it.label }
        assertTrue(labels.all { it.isNotBlank() })
        assertTrue("工具标签重复", labels.size == labels.toSet().size)
        assertTrue(EditorTool.entries.size == 16)
    }
}