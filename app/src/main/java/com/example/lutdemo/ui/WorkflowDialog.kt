package com.example.lutdemo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lutdemo.core.adjust.ScopeMode
import com.example.lutdemo.core.automation.EditRule
import com.example.lutdemo.core.automation.RuleAction
import com.example.lutdemo.core.automation.RuleCondition
import com.example.lutdemo.core.automation.RuleField
import com.example.lutdemo.core.automation.RuleOp
import com.example.lutdemo.core.params.SegmentClass
import com.example.lutdemo.ui.components.ChipSelector

/**
 * 「工作流」面板：非破坏性步骤历史 / 工程、自动化规则、专业监视、
 * GPU 与色彩管理、端侧智能蒙版与场景增强。
 *
 * 所有开关都只是改参数与渲染路径，不触碰原图像素；
 * 批量任务由前台服务执行，因此关掉这个对话框也不影响处理。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkflowDialog(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onExportProject: () -> Unit,
    onImportProject: () -> Unit,
    onExportRules: () -> Unit,
    onImportRules: () -> Unit,
    onDismiss: () -> Unit
) {
    var ruleName by remember { mutableStateOf("") }
    var ruleField by remember { mutableStateOf(RuleField.ISO) }
    var ruleOp by remember { mutableStateOf(RuleOp.GTE) }
    var ruleValue by remember { mutableStateOf("1600") }
    var ruleRecipe by remember { mutableStateOf("airy") }
    var rulePriority by remember { mutableStateOf("10") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("工作流与专业工具") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(470.dp).verticalScroll(rememberScrollState())
            ) {
                Text("编辑步骤（${state.editSteps.size}）", style = MaterialTheme.typography.titleSmall)
                if (state.editSteps.isEmpty()) {
                    Text("还没有编辑步骤。开始调色后这里会记录每一步，可随时点回任意一步。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    state.editSteps.takeLast(12).forEachIndexed { i, step ->
                        val index = (state.editSteps.size - 12).coerceAtLeast(0) + i
                        FilterChip(
                            selected = index == state.editCursor,
                            onClick = { viewModel.jumpToStep(index) },
                            label = { Text("${index + 1}. ${step.label}") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportProject, modifier = Modifier.weight(1f)) { Text("导出工程") }
                    OutlinedButton(onClick = onImportProject, modifier = Modifier.weight(1f)) { Text("导入工程") }
                }

                Text("规则化自动化（批量 / AI 批量时逐张判定）", style = MaterialTheme.typography.titleSmall)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = state.rulesEnabled, onCheckedChange = viewModel::setRulesEnabled)
                    Text("启用规则", modifier = Modifier.padding(start = 8.dp))
                }
                state.rules.forEach { rule ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = (if (rule.enabled) "● " else "○ ") + rule.name + "（P${rule.priority}）",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.toggleRule(rule.id) }) { Text(if (rule.enabled) "停用" else "启用") }
                        TextButton(onClick = { viewModel.deleteRule(rule.id) }) { Text("删除") }
                    }
                }
                OutlinedTextField(value = ruleName, onValueChange = { ruleName = it },
                    label = { Text("新规则名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ChipSelector(
                    options = listOf(RuleField.ISO, RuleField.MEAN_LUMA, RuleField.MODEL, RuleField.SCENE)
                        .map { it to it.label },
                    selected = ruleField, onSelect = { ruleField = it }
                )
                ChipSelector(
                    options = listOf(RuleOp.GTE, RuleOp.LT, RuleOp.EQ, RuleOp.CONTAINS).map { it to it.label },
                    selected = ruleOp, onSelect = { ruleOp = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ruleValue, onValueChange = { ruleValue = it },
                        label = { Text("阈值") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = ruleRecipe, onValueChange = { ruleRecipe = it },
                        label = { Text("配方 id") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = rulePriority, onValueChange = { rulePriority = it },
                        label = { Text("优先级") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        if (ruleName.isNotBlank() && ruleRecipe.isNotBlank()) {
                            viewModel.addRule(
                                EditRule(
                                    id = System.currentTimeMillis(),
                                    name = ruleName.trim(),
                                    priority = rulePriority.toIntOrNull() ?: 0,
                                    conditions = listOf(RuleCondition(ruleField, ruleOp, ruleValue)),
                                    action = RuleAction(recipeId = ruleRecipe.trim())
                                )
                            )
                            ruleName = ""
                        }
                    }, modifier = Modifier.weight(1f)) { Text("添加规则") }
                    OutlinedButton(onClick = onImportRules, modifier = Modifier.weight(1f)) { Text("导入") }
                    OutlinedButton(onClick = onExportRules, modifier = Modifier.weight(1f)) { Text("导出") }
                }

                Text("专业监视 / 渲染与色彩", style = MaterialTheme.typography.titleSmall)
                ChipSelector(
                    options = ScopeMode.entries.map { it to it.label },
                    selected = state.scopeMode, onSelect = viewModel::setScopeMode
                )
                listOf(
                    Triple("GPU 预览加速（失败自动回退 CPU）", state.gpuEnabled, viewModel::setGpuEnabled),
                    Triple("广色域 Display P3 预览", state.wideGamut, viewModel::setWideGamut),
                    Triple("软打样（模拟 sRGB 输出）", state.softProof, viewModel::setSoftProof)
                ).forEach { (label, checked, setter) ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = checked, onCheckedChange = setter)
                        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                OutlinedTextField(
                    value = state.copyright,
                    onValueChange = viewModel::setCopyright,
                    label = { Text("版权 / 作者（写入 XMP-IPTC）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("端侧智能蒙版 / 场景增强", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SegmentClass.entries.forEach { target ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.createSegmentMask(target) },
                            label = { Text(target.label) }
                        )
                    }
                    FilterChip(selected = false, onClick = viewModel::enhanceScene, label = { Text("场景增强") })
                }
                if (state.segmentStatus.isNotBlank()) {
                    Text(state.segmentStatus, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                }
                Text("智能蒙版由内置 TFLite 模型（人物）或端侧启发式分割（天空 / 主体 / 背景）生成，全程离线；可在「局部」里继续调参数、密度与组合方式。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } }
    )
}
