package com.example.lutdemo.ui.theme

import android.content.Context

/** 主题模式：跟随系统 / 强制浅色 / 强制深色 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色");

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/**
 * 主题模式的本机存储（应用私有 SharedPreferences）。
 * 与 AI Key 一样只存本机，不随任何导出文件带走。
 */
object ThemePrefs {
    private const val PREF = "ui_settings"
    private const val KEY = "theme_mode"

    fun load(context: Context): ThemeMode {
        val name = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY, null)
        return ThemeMode.fromName(name)
    }

    fun save(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, mode.name)
            .apply()
    }
}