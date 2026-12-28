package com.example.lutdemo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 全局设计令牌。
 *
 * 照片编辑类界面统一使用纯暗背景：任何彩色底都会影响用户对照片颜色的判断。
 * 强调色只保留一个暖金，用在「选中 / 关键动作」上，克制但精致。
 */
object Ld {
    /** 页面底色（近黑） */
    val Bg = Color(0xFF08080A)
    val Bg2 = Color(0xFF0E0E11)

    /** 卡片 / 面板底 */
    val Card = Color(0xFF15151A)
    val Card2 = Color(0xFF1C1C22)

    /** 画布底（照片外围留黑） */
    val CanvasBg = Color(0xFF0B0B0E)

    /** 1px 分隔线 */
    val Line = Color(0x14FFFFFF)

    /** 文字层级 */
    val Txt = Color(0xFFF3F3F6)
    val Sub = Color(0xFFC4C4CD)
    val Dim = Color(0xFF86868F)
    val Dim2 = Color(0xFF5C5C66)

    /** 强调色（暖金） */
    val Accent = Color(0xFFE4B04E)
    val AccentDeep = Color(0xFFC9922F)
    val AccentSoft = Color(0x24E4B04E)
    val AccentLine = Color(0x73E4B04E)

    /** 白色低透明度叠层（按钮底、输入框底） */
    val Shade = Color(0x0DFFFFFF)
    val Shade2 = Color(0x08FFFFFF)
}

private val DarkScheme = darkColorScheme(
    primary = Ld.Accent,
    onPrimary = Color(0xFF151006),
    primaryContainer = Ld.AccentSoft,
    onPrimaryContainer = Ld.Accent,
    secondary = Ld.Sub,
    onSecondary = Ld.Bg,
    background = Ld.Bg,
    onBackground = Ld.Txt,
    surface = Ld.Bg2,
    onSurface = Ld.Txt,
    surfaceVariant = Ld.Card,
    onSurfaceVariant = Ld.Dim,
    outline = Color(0xFF2A2A31),
    outlineVariant = Ld.Line,
    error = Color(0xFFFF6B6B),
    scrim = Color(0xCC000000)
)

private val AppTypography = Typography(
    bodySmall = TextStyle(fontSize = 11.5.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun LutDemoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme, typography = AppTypography, content = content)
}
