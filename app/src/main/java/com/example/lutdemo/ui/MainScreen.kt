package com.example.lutdemo.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lutdemo.ui.components.LdTextField
import com.example.lutdemo.ui.theme.Ld

/**
 * 应用外壳：首页 / 编辑器两个路由 + 一次性提示 + 两个弹窗。
 *
 * 首页 → 编辑器用「右侧推入」的转场，返回时反向退出，空间关系一目了然。
 */
@Composable
fun MainScreen(viewModel: EditorViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // 一次性消息 → Snackbar
    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    // 系统相册（Photo Picker，无需存储权限）
    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(viewModel::onImageSelected) }

    // 本地文件选择（SAF，用来选 .cube）
    val pickLut = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::onLutSelected) }

    val launchImagePicker: () -> Unit = {
        pickImage.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }
    val launchLutPicker: () -> Unit = { pickLut.launch(arrayOf("*/*")) }

    // 弹窗打开时系统返回键先关弹窗，不直接退出
    BackHandler(enabled = state.showAiKeyDialog) { viewModel.dismissAiKeyDialog() }
    BackHandler(enabled = state.crashLog != null) { viewModel.consumeCrashLog() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ld.Bg)
    ) {
        AnimatedContent(
            targetState = state.route,
            transitionSpec = {
                if (targetState == EditorRoute.EDITOR) {
                    (slideInHorizontally(animationSpec = tween(420)) { it / 5 } +
                        fadeIn(animationSpec = tween(300))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(420)) { -it / 8 } +
                            fadeOut(animationSpec = tween(280)))
                } else {
                    (slideInHorizontally(animationSpec = tween(420)) { -it / 8 } +
                        fadeIn(animationSpec = tween(300))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(380)) { it } +
                            fadeOut(animationSpec = tween(240)))
                }
            },
            label = "route"
        ) { route ->
            when (route) {
                EditorRoute.HOME -> HomeScreen(
                    state = state,
                    onImport = launchImagePicker,
                    onOpenRecent = viewModel::openRecent,
                    onOpenSettings = viewModel::showAiKeyDialog
                )

                EditorRoute.EDITOR -> EditorScreen(
                    state = state,
                    viewModel = viewModel,
                    onImport = launchImagePicker,
                    onImportLut = launchLutPicker
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) { data ->
            Snackbar(
                containerColor = Ld.Card2,
                contentColor = Ld.Txt,
                shape = RoundedCornerShape(99.dp)
            ) {
                Text(text = data.visuals.message, fontSize = 11.5.sp)
            }
        }
    }

    // 上次崩溃日志：方便远程定位闪退
    state.crashLog?.let { log ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = viewModel::consumeCrashLog,
            containerColor = Ld.Card2,
            titleContentColor = Ld.Txt,
            textContentColor = Ld.Sub,
            title = { Text("上次崩溃日志", fontSize = 15.sp) },
            text = {
                SelectionContainer {
                    Text(
                        text = log,
                        style = androidx.compose.material3.LocalTextStyle.current.copy(
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        ),
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .height(320.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(log))
                    viewModel.consumeCrashLog()
                }) { Text("复制并关闭", color = Ld.Accent) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::consumeCrashLog) {
                    Text("关闭", color = Ld.Dim)
                }
            }
        )
    }

    // Gemini Key 输入
    if (state.showAiKeyDialog) {
        var key by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = viewModel::dismissAiKeyDialog,
            containerColor = Ld.Card2,
            titleContentColor = Ld.Txt,
            textContentColor = Ld.Sub,
            title = { Text("填入 Gemini 免费 API Key", fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "到 aistudio.google.com 免费申请一个 Key。填一次即长期保存在本机，"
                            + "只用于把你选中的这张照片发给 Gemini 分析，不上传别的数据。",
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = Ld.Dim
                    )
                    LdTextField(
                        value = key,
                        onValueChange = { key = it },
                        placeholder = "AIza…"
                    )
                    Text(
                        text = "免费额度每天上千次，每月修 20 张远远用不完。",
                        fontSize = 10.5.sp,
                        color = Ld.Dim2
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.submitAiKey(key) }) {
                    Text("保存并修图", color = Ld.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAiKeyDialog) {
                    Text("取消", color = Ld.Dim)
                }
            }
        )
    }
}
