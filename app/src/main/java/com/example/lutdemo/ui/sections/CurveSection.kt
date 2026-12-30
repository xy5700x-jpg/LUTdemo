package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.CurveEditor
import com.example.lutdemo.ui.components.SectionCard

/**
 * 「曲线」分页：RGB 总曲线 + 独立 R/G/B 通道曲线，可拖动、可加点。
 */
@Composable
fun CurveSection(state: EditorUiState, viewModel: EditorViewModel) {
    val curve = state.params.toneCurve
    SectionCard(title = "色调曲线") {
        CurveEditor(
            curve = curve,
            histogram = state.histogram,
            onChange = { channel, points -> viewModel.updateCurve(channel, points) },
            onReset = { channel -> viewModel.resetCurve(channel) }
        )
        if (!curve.isIdentity) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                TextButton(onClick = viewModel::resetToneCurve) { Text("重置全部曲线") }
            }
            Text(
                text = if (curve.hasChannelCurves) "总曲线 + 单通道曲线已启用（先总曲线，再单通道曲线）"
                else "总曲线已启用",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Text(
                text = "当前为恒等曲线。把控制点向上拖提亮、向下拖压暗；" +
                    "切到「红 / 绿 / 蓝」通道可以单独偏移颜色，做胶片色偏。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
