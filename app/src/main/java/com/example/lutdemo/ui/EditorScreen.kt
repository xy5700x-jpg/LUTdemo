package com.example.lutdemo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.ui.components.AdjustPanel
import com.example.lutdemo.ui.components.AiPanel
import com.example.lutdemo.ui.components.ExportSheet
import com.example.lutdemo.ui.components.LdIcon
import com.example.lutdemo.ui.components.LdIconKind
import com.example.lutdemo.ui.components.LutStrip
import com.example.lutdemo.ui.components.SegmentedTabs
import com.example.lutdemo.ui.components.SmallBadge
import com.example.lutdemo.ui.components.WatermarkPanel
import com.example.lutdemo.ui.theme.Ld

/** 三个面板的页签文案 */
private val TAB_LABELS = listOf("调色", "水印", "AI 修图")

/**
 * 编辑器主界面：顶栏 / 画布 / 风格胶片条 / 底部参数面板。
 *
 * 布局刻意让照片占据最大面积，工具全部收在底部抽屉里（同 Lightroom / VSCO 的做法）。
 */
@Composable
fun EditorScreen(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onImport: () -> Unit,
    onImportLut: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showExport by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }

    // 系统返回键：编辑器 → 首页（而不是直接退出 App）；导出抽屉打开时先关抽屉
    BackHandler(enabled = !showExport) { viewModel.backHome() }

    // AI 出结果后自动切到 AI 页看说明
    LaunchedEffect(state.aiResult) {
        if (state.aiResult != null) tab = 2
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ld.Bg)
    ) {
        EditorTopBar(
            state = state,
            onBack = viewModel::backHome,
            onExport = { showExport = true }
        )

        EditorCanvas(
            state = state,
            showOriginal = showOriginal,
            onOriginalChange = { showOriginal = it },
            onImport = onImport
        )

        Spacer(Modifier.height(4.dp))
        LutStrip(
            previews = state.lutPreviews,
            originalThumb = state.originalThumb,
            selectedPath = state.params.lutPath,
            onSelect = { preview ->
                if (preview == null) viewModel.clearLut() else viewModel.applyLut(preview.path)
            }
        )

        EditorSheet(
            state = state,
            tab = tab,
            onTabChange = { tab = it },
            viewModel = viewModel,
            onImportLut = onImportLut
        )
    }

    if (showExport) {
        ExportSheet(
            state = state,
            onDismiss = { showExport = false },
            onExport = { format, quality, keepExif ->
                showExport = false
                viewModel.export(format, quality, keepExif)
            }
        )
    }
}

/** 顶栏：返回 / 文件名与尺寸 / 导出 */
@Composable
private fun EditorTopBar(
    state: EditorUiState,
    onBack: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        RoundIconButton(kind = LdIconKind.BACK, onClick = onBack)
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = state.imageName,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ld.Txt,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(text = state.sizeText, fontSize = 10.sp, color = Ld.Dim2)
        }
        RoundIconButton(
            kind = LdIconKind.EXPORT,
            enabled = state.hasImage,
            onClick = onExport
        )
    }
}

/** 圆形图标按钮 */
@Composable
private fun RoundIconButton(
    kind: LdIconKind,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color(0x0FFFFFFF))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        LdIcon(
            kind = kind,
            size = 17.dp,
            color = if (enabled) Ld.Txt else Ld.Dim2,
            stroke = if (kind == LdIconKind.BACK) 2.2.dp else 2.dp
        )
    }
}

/** 画布：照片 + 长按对比 + AI 扫描层 */
@Composable
private fun ColumnScope.EditorCanvas(
    state: EditorUiState,
    showOriginal: Boolean,
    onOriginalChange: (Boolean) -> Unit,
    onImport: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 14.dp)
            .padding(bottom = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(18.dp))
                .background(Ld.CanvasBg)
                .border(1.dp, Color(0x0EFFFFFF), RoundedCornerShape(18.dp))
        ) {
            val bitmap = if (showOriginal) state.original else (state.processed ?: state.original)
            if (bitmap != null) {
                val image = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    bitmap = image,
                    contentDescription = "当前照片",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                EmptyCanvas(onImport = onImport)
            }

            if (state.aiLoading) {
                ScanOverlay()
            }
            if (showOriginal) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    SmallBadge("原图")
                }
            }
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Ld.Accent, strokeWidth = 2.dp)
                }
            }
        }

        if (state.hasImage) {
            CompareButton(
                active = showOriginal,
                onActiveChange = onOriginalChange,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
            )
        }
    }
}

/** 没选照片时的引导 */
@Composable
private fun EmptyCanvas(onImport: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable { onImport() },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LdIcon(LdIconKind.IMAGE, size = 34.dp, color = Ld.Dim2, stroke = 1.6.dp)
        Spacer(Modifier.height(12.dp))
        Text(text = "还没有选照片", fontSize = 12.5.sp, color = Ld.Dim)
        Spacer(Modifier.height(6.dp))
        Text(text = "点这里从相册导入", fontSize = 11.5.sp, color = Ld.Accent)
    }
}

/** 长按对比：按住显示原图，松手回到效果图 */
@Composable
private fun CompareButton(
    active: Boolean,
    onActiveChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val background by animateColorAsState(
        targetValue = if (active) Ld.Accent else Color(0xCC0F0F12),
        animationSpec = tween(160),
        label = "compareBg"
    )
    val contentColor = if (active) Color(0xFF151006) else Ld.Txt
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(background)
            .border(
                width = 1.dp,
                color = if (active) Color.Transparent else Color(0x21FFFFFF),
                shape = RoundedCornerShape(99.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onActiveChange(true)
                        tryAwaitRelease()
                        onActiveChange(false)
                    }
                )
            }
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LdIcon(LdIconKind.COMPARE, size = 13.dp, color = contentColor, stroke = 1.8.dp)
        Spacer(Modifier.width(6.dp))
        Text(text = "长按对比", fontSize = 11.sp, color = contentColor)
    }
}

/** AI 分析时的扫描光带 */
@Composable
private fun ScanOverlay() {
    val transition = rememberInfiniteTransition(label = "scan")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanProgress"
    )
    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val band = 90.dp.toPx()
                    val y = size.height * progress
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Ld.Accent.copy(alpha = 0.32f),
                                Color.White.copy(alpha = 0.5f),
                                Ld.Accent.copy(alpha = 0.32f),
                                Color.Transparent
                            ),
                            startY = y - band,
                            endY = y + band
                        ),
                        topLeft = Offset(0f, y - band),
                        size = Size(size.width, band * 2f)
                    )
                }
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) {
            SmallBadge("AI 正在分析画面…")
        }
    }
}

/** 底部参数面板 */
@Composable
private fun EditorSheet(
    state: EditorUiState,
    tab: Int,
    onTabChange: (Int) -> Unit,
    viewModel: EditorViewModel,
    onImportLut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(268.dp)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF141419), Color(0xFF0C0C0F)))
            )
            .border(
                width = 1.dp,
                color = Color(0x0DFFFFFF),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            )
    ) {
        SegmentedTabs(
            labels = TAB_LABELS,
            selected = tab,
            onSelect = onTabChange
        )

        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                fadeIn(animationSpec = tween(240)) togetherWith fadeOut(animationSpec = tween(140))
            },
            label = "panel"
        ) { index ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 6.dp, bottom = 22.dp)
            ) {
                when (index) {
                    0 -> AdjustPanel(
                        adjustments = state.params.adjustments,
                        hasLut = state.params.lutPath != null,
                        lutStrength = state.params.lutStrength,
                        score = state.photoScore,
                        analyzing = state.analyzing,
                        onChange = { updated -> viewModel.updateAdjustments { updated } },
                        onStrength = viewModel::setLutStrength,
                        onReset = viewModel::resetAdjustments,
                        onImportLut = onImportLut,
                        onAutoEnhance = viewModel::autoEnhance,
                        onAnalyze = viewModel::analyzePhoto,
                        onSavePreset = viewModel::savePreset,
                        onLoadPreset = viewModel::loadPreset
                    )

                    1 -> WatermarkPanel(
                        config = state.params.watermark,
                        exif = state.exif,
                        onUpdate = { updated -> viewModel.updateWatermark { updated } }
                    )

                    else -> AiPanel(
                        loading = state.aiLoading,
                        result = state.aiResult,
                        onAi = viewModel::onAiRetouch
                    )
                }
            }
        }
    }
}
