package com.example.lutdemo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 浅色主题：去掉动态取色以保证可复现。
 * 修图 App 的浅色方案偏中性灰，避免环境色干扰对画面色彩的判断。
 */
private val LightScheme = lightColorScheme(
    primary = Color(0xFF1F6FEB),
    onPrimary = Color.White,
    secondary = Color(0xFF4C6B8A),
    background = Color(0xFFF7F8FA),
    surface = Color.White,
    surfaceVariant = Color(0xFFE8ECF2),
    onSurface = Color(0xFF15181C),
    onSurfaceVariant = Color(0xFF42474E)
)

/**
 * 深色主题：修图时更常用——低环境亮度让画面色彩判断更准，也更省电（OLED）。
 * 背景用近黑而非纯黑，保留层次；primary 提亮以保证深底上的可读性。
 */
private val DarkScheme = darkColorScheme(
    primary = Color(0xFF7FB3FF),
    onPrimary = Color(0xFF0A2540),
    secondary = Color(0xFF9FB6CC),
    background = Color(0xFF101318),
    surface = Color(0xFF171B21),
    surfaceVariant = Color(0xFF232A33),
    onSurface = Color(0xFFE6E9EE),
    onSurfaceVariant = Color(0xFFAEB6C0)
)

/**
 * @param mode 主题模式；[ThemeMode.SYSTEM] 时跟随系统深浅色设置
 */
@Composable
fun LutDemoTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        content = content
    )
}