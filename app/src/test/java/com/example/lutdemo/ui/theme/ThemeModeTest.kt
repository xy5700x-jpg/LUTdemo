package com.example.lutdemo.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/** 主题模式解析单测（纯枚举逻辑，无 Android 依赖） */
class ThemeModeTest {

    @Test
    fun `按名称解析`() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromName("LIGHT"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromName("DARK"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("SYSTEM"))
    }

    @Test
    fun `非法或空名称回退跟随系统`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(""))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("dark"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("未知"))
    }

    @Test
    fun `三个模式标签互不相同`() {
        val labels = ThemeMode.entries.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
    }
}