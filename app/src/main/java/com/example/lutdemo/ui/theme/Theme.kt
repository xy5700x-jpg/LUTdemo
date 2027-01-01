package com.example.lutdemo.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 浅色主题：暖纸底 + 琥珀金强调（与深色同一设计语言）。
 * 金色在浅底上压暗为棕金以保证对比度；去掉动态取色以保证可复现。
 */
private val LightScheme = lightColorScheme(
    primary = Color(0xFF9A6B1F),
    onPrimary = Color.White,
    secondary = Color(0xFF6B5B3E),
    background = Color(0xFFF7F5F0),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEDE9E0),
    onSurface = Color(0xFF171512),
    onSurfaceVariant = Color(0xFF5C5648),
    outline = Color(0xFFD8D2C4),
    outlineVariant = Color(0xFFE4DFD3)
)

/**
 * 深色主题（设计稿基准）：近黑 #08080A + 琥珀金 #E4B04E。
 * 层次靠明度（#15151A / #1C1C22）不靠彩色；文字三级 #F3F3F6 / #86868F / #5C5C66。
 * 低环境亮度让画面色彩判断更准，也更省电（OLED）。
 */
private val DarkScheme = darkColorScheme(
    primary = Color(0xFFD9B879),
    onPrimary = Color(0xFF191204),
    secondary = Color(0xFFC7B28A),
    background = Color(0xFF08080A),
    surface = Color(0xFF15151A),
    surfaceVariant = Color(0xFF1C1C22),
    onSurface = Color(0xFFF3F3F6),
    onSurfaceVariant = Color(0xFF86868F),
    outline = Color(0xFF3A3A42),
    outlineVariant = Color(0xFF26262C)
)

/**
 * @param mode 主题模式；[ThemeMode.SYSTEM] 时跟随系统深浅色设置。
 * 切换主题时所有颜色做 320ms 平滑过渡（animateColorAsState），不再生硬跳变。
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
    val target = if (dark) DarkScheme else LightScheme
    MaterialTheme(
        colorScheme = target.animated(),
        content = content
    )
}

/** 把目标配色方案的每个关键色做成动画色，整体平滑过渡 */
@Composable
private fun ColorScheme.animated(): ColorScheme {
    @Composable
    fun a(c: Color): Color = animateColorAsState(c, tween(320), label = "themeColor").value
    return copy(
        primary = a(primary),
        onPrimary = a(onPrimary),
        secondary = a(secondary),
        background = a(background),
        surface = a(surface),
        surfaceVariant = a(surfaceVariant),
        onSurface = a(onSurface),
        onSurfaceVariant = a(onSurfaceVariant),
        outline = a(outline),
        outlineVariant = a(outlineVariant)
    )
}