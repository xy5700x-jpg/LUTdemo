package com.example.lutdemo.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.params.LocalMask
import com.example.lutdemo.core.params.MaskCombine
import com.example.lutdemo.core.params.MaskRange
import com.example.lutdemo.core.params.MaskType
import com.example.lutdemo.core.params.RangeKind
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.ChipSelector
import com.example.lutdemo.ui.components.SectionCard
import kotlin.math.roundToInt

/**
 * 「局部」分页：线性渐变 / 径向 / 画笔三种自研蒙版，
 * 每个蒙版可单独设置曝光、对比度、色温、色调、饱和度、自然饱和度。
 */
@Composable
fun LocalSection(state: EditorUiState, viewModel: EditorViewModel) {
    val masks = state.params.localMasks

    SectionCard(title = "添加蒙版") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MaskType.entries.forEach { type ->
                OutlinedButton(
                    onClick = { viewModel.addMask(type) },
                    modifier = Modifier.weight(1f)
                ) { Text(type.label) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.addRangeMask(RangeKind.COLOR) },
                modifier = Modifier.weight(1f)
            ) { Text("颜色范围") }
            OutlinedButton(
                onClick = { viewModel.addRangeMask(RangeKind.LUMA) },
                modifier = Modifier.weight(1f)
            ) { Text("亮度范围") }
        }
        Text(
            text = "局部蒙版只影响选中区域：线性渐变适合压暗天空 / 提亮前景，径向适合给主体补光，" +
                "画笔可以点按叠加笔触；颜色 / 亮度范围按像素属性自动选取，蒙版之间还支持叠加 / 减去 / 相交。" +
                "画笔可以点按叠加笔触；全部参数可序列化进预设，预览与导出完全一致。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (masks.isEmpty()) {
        SectionCard(title = "当前没有局部蒙版") {
            Text(
                text = "在上方添加一个后，画面下方会出现「取点」按钮，可在预览上直接指定位置。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    masks.forEach { mask ->
        val selected = mask.id == state.selectedMaskId
        SectionCard(title = mask.name + if (selected) "（编辑中）" else "") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectMask(mask.id) },
                    label = { Text(if (selected) "正在编辑" else "编辑") }
                )
                FilterChip(
                    selected = mask.enabled,
                    onClick = { viewModel.updateMask(mask.id) { it.copy(enabled = !it.enabled) } },
                    label = { Text(if (mask.enabled) "已启用" else "已停用") }
                )
                TextButton(onClick = { viewModel.removeMask(mask.id) }) { Text("删除") }
            }
            if (selected) {
                MaskEditor(mask = mask, state = state, viewModel = viewModel)
            } else {
                val adj = mask.adjustments
                Text(
                    text = "曝光 ${adj.exposure.roundToInt()} · 对比 ${adj.contrast.roundToInt()} · " +
                        "饱和 ${adj.saturation.roundToInt()}" +
                        (if (adj.blur > 0f) " · 模糊 ${adj.blur.roundToInt()}" else "") +
                        (if (adj.mosaic > 0f) " · 马赛克 ${adj.mosaic.roundToInt()}" else "") +
                        if (!mask.hasArea) "（还没有画区域）" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MaskEditor(mask: LocalMask, state: EditorUiState, viewModel: EditorViewModel) {
    val id = mask.id
    // ---- 区域形状
    when (mask.type) {
        MaskType.LINEAR -> {
            AdjustSlider(
                label = "方向角度",
                value = mask.angle,
                valueRange = 0f..360f,
                valueText = "${mask.angle.roundToInt()}°",
                onChange = { v -> viewModel.updateMask(id) { it.copy(angle = v) } }
            )
            AdjustSlider(
                label = "渐变位置",
                value = mask.position,
                valueRange = 0f..1f,
                valueText = "${(mask.position * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateMask(id) { it.copy(position = v) } }
            )
            AdjustSlider(
                label = "羽化宽度",
                value = mask.feather,
                valueRange = 0.02f..1f,
                valueText = "${(mask.feather * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateMask(id) { it.copy(feather = v) } }
            )
        }

        MaskType.RADIAL -> {
            AdjustSlider(
                label = "水平半径",
                value = mask.radiusU,
                valueRange = 0.05f..0.9f,
                valueText = "${(mask.radiusU * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateMask(id) { it.copy(radiusU = v) } }
            )
            AdjustSlider(
                label = "垂直半径",
                value = mask.radiusV,
                valueRange = 0.05f..0.9f,
                valueText = "${(mask.radiusV * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateMask(id) { it.copy(radiusV = v) } }
            )
            AdjustSlider(
                label = "羽化",
                value = mask.feather,
                valueRange = 0.02f..1f,
                valueText = "${(mask.feather * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateMask(id) { it.copy(feather = v) } }
            )
            FilterChip(
                selected = mask.invert,
                onClick = { viewModel.updateMask(id) { it.copy(invert = !it.invert) } },
                label = { Text(if (mask.invert) "反向：只影响外部" else "正向：只影响内部") }
            )
        }

        MaskType.BRUSH -> {
            AdjustSlider(
                label = "笔触大小",
                value = state.brushRadius,
                valueRange = 0.01f..0.4f,
                valueText = "${(state.brushRadius * 100).roundToInt()}%",
                onChange = { v -> viewModel.setBrushRadius(v) }
            )
            AdjustSlider(
                label = "笔触硬度",
                value = state.brushHardness * 100f,
                valueRange = 10f..100f,
                valueText = "${(state.brushHardness * 100).roundToInt()}%",
                onChange = { v -> viewModel.setBrushHardness(v / 100f) }
            )
            AdjustSlider(
                label = "流量",
                value = state.brushFlow * 100f,
                valueRange = 5f..100f,
                valueText = "${(state.brushFlow * 100).roundToInt()}%",
                onChange = { v -> viewModel.setBrushFlow(v / 100f) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.maskEraseMode,
                    onClick = viewModel::toggleMaskErase,
                    label = { Text(if (state.maskEraseMode) "擦除模式（进行中）" else "擦除模式") }
                )
            }
            Text(
                text = "已落笔 ${mask.stamps.size} 个笔触" +
                    if (mask.eraseStamps.isNotEmpty()) "，已擦除 ${mask.eraseStamps.size} 笔" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (mask.stamps.isNotEmpty()) {
                TextButton(onClick = { viewModel.updateMask(id) { it.copy(stamps = it.stamps.dropLast(1)) } }) {
                    Text("撤销最后一笔")
                }
                TextButton(onClick = { viewModel.updateMask(id) { it.copy(stamps = emptyList()) } }) {
                    Text("清空笔触")
                }
            }
            if (mask.eraseStamps.isNotEmpty()) {
                TextButton(onClick = { viewModel.updateMask(id) { it.copy(eraseStamps = it.eraseStamps.dropLast(1)) } }) {
                    Text("撤销擦除")
                }
                TextButton(onClick = { viewModel.updateMask(id) { it.copy(eraseStamps = emptyList()) } }) {
                    Text("清空擦除")
                }
            }
        }
    }

    // 蒙版密度（整体强度）与空间效果（模糊 / 马赛克）
    AdjustSlider(
        label = "蒙版密度",
        value = mask.density * 100f,
        valueRange = 0f..100f,
        valueText = "${(mask.density * 100).roundToInt()}%",
        onChange = { v -> viewModel.updateMask(id) { it.copy(density = v / 100f) } }
    )

    // 布尔组合：叠加 / 减去 / 相交（减去与相交只修饰前面蒙版，不自带调整）
    ChipSelector(
        options = MaskCombine.entries.map { it to it.label },
        selected = mask.combine,
        onSelect = { mode -> viewModel.updateMask(id) { it.copy(combine = mode) } }
    )
    if (mask.combine != MaskCombine.ADD) {
        Text(
            text = "「${mask.combine.label}」会修饰前面所有蒙版的生效区域；建议放在需要挖洞 / 限定范围的蒙版之后。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // 范围蒙版编辑器：颜色 / 亮度 / 智能分割
    val range = mask.range
    if (range != null) {
        Text("范围选取：${range.kind.label}", style = MaterialTheme.typography.titleSmall)
        when (range.kind) {
            RangeKind.COLOR -> {
                AdjustSlider(
                    label = "目标色相",
                    value = range.hue,
                    valueRange = 0f..360f,
                    valueText = "${range.hue.roundToInt()}°",
                    onChange = { v -> viewModel.updateMask(id) { it.copy(range = range.copy(hue = v)) } }
                )
                AdjustSlider(
                    label = "色相容差",
                    value = range.hueTolerance,
                    valueRange = 5f..120f,
                    valueText = "${range.hueTolerance.roundToInt()}°",
                    onChange = { v -> viewModel.updateMask(id) { it.copy(range = range.copy(hueTolerance = v)) } }
                )
                AdjustSlider(
                    label = "最低饱和度",
                    value = range.minSaturation * 100f,
                    valueRange = 0f..80f,
                    valueText = "${(range.minSaturation * 100).roundToInt()}%",
                    onChange = { v -> viewModel.updateMask(id) { it.copy(range = range.copy(minSaturation = v / 100f)) } }
                )
            }
            RangeKind.LUMA -> Unit
            RangeKind.SEGMENT -> {
                Text(
                    text = "智能分割：${range.segment.label}（端侧生成，可在「工作流」里重新生成）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (range.kind != RangeKind.SEGMENT) {
            AdjustSlider(
                label = "亮度下限",
                value = range.lumaMin * 100f,
                valueRange = 0f..100f,
                valueText = "${(range.lumaMin * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateMask(id) { it.copy(range = range.copy(lumaMin = v / 100f)) } }
            )
            AdjustSlider(
                label = "亮度上限",
                value = range.lumaMax * 100f,
                valueRange = 0f..100f,
                valueText = "${(range.lumaMax * 100).roundToInt()}%",
                onChange = { v -> viewModel.updateMask(id) { it.copy(range = range.copy(lumaMax = v / 100f)) } }
            )
        }
        TextButton(onClick = { viewModel.updateMask(id) { it.copy(range = null) } }) {
            Text("切回几何蒙版")
        }
    } else {
        OutlinedButton(onClick = {
            viewModel.updateMask(id) {
                it.copy(range = MaskRange(kind = RangeKind.COLOR))
            }
        }) { Text("改用颜色范围选取") }
    }

    // 取点开关（画笔 / 径向 / 线性都可在画面上点选）
    val tapLabel = when (mask.type) {
        MaskType.RADIAL -> if (state.maskTapActive) "点画面设置中心（进行中）" else "点画面设置中心"
        MaskType.BRUSH -> if (state.maskTapActive) "在画面上点按落笔（进行中）" else "在画面上落笔"
        MaskType.LINEAR -> if (state.maskTapActive) "点画面设置渐变位置（进行中）" else "点画面设置渐变位置"
    }
    FilterChip(
        selected = state.maskTapActive,
        onClick = viewModel::toggleMaskTap,
        label = { Text(tapLabel) }
    )

    // ---- 区域内的调整量
    val adj = mask.adjustments
    AdjustSlider(
        label = "曝光",
        value = adj.exposure,
        valueRange = -100f..100f,
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(exposure = v)) } }
    )
    AdjustSlider(
        label = "对比度",
        value = adj.contrast,
        valueRange = -100f..100f,
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(contrast = v)) } }
    )
    AdjustSlider(
        label = "色温",
        value = adj.temperature,
        valueRange = -100f..100f,
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(temperature = v)) } }
    )
    AdjustSlider(
        label = "色调",
        value = adj.tint,
        valueRange = -100f..100f,
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(tint = v)) } }
    )
    AdjustSlider(
        label = "饱和度",
        value = adj.saturation,
        valueRange = -100f..100f,
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(saturation = v)) } }
    )
    AdjustSlider(
        label = "自然饱和度",
        value = adj.vibrance,
        valueRange = -100f..100f,
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(vibrance = v)) } }
    )
    AdjustSlider(
        label = "局部模糊（移轴 / 背景虚化）",
        value = adj.blur,
        valueRange = 0f..100f,
        valueText = if (adj.blur <= 0f) "关" else "${adj.blur.roundToInt()}",
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(blur = v)) } }
    )
    AdjustSlider(
        label = "局部马赛克（隐私打码）",
        value = adj.mosaic,
        valueRange = 0f..100f,
        valueText = if (adj.mosaic <= 0f) "关" else "${adj.mosaic.roundToInt()}",
        onChange = { v -> viewModel.updateMask(id) { it.copy(adjustments = it.adjustments.copy(mosaic = v)) } }
    )
}
