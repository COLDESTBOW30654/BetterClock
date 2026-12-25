package de.jeanlucmakiola.clockula.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.DayKindFilter
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalStatement
import de.jeanlucmakiola.clockula.domain.repeat.HolidayMatcher
import de.jeanlucmakiola.clockula.domain.repeat.LabelMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.NumberExpr
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import de.jeanlucmakiola.clockula.domain.repeat.RulePriority
import de.jeanlucmakiola.clockula.domain.repeat.StreakPosition
import de.jeanlucmakiola.clockula.domain.repeat.TimeCompareOp
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.alarms.BlockEditorViewMode
import de.jeanlucmakiola.clockula.ui.alarms.BlockFeedback
import de.jeanlucmakiola.clockula.ui.alarms.RepeatBlockParamDialog
import de.jeanlucmakiola.clockula.ui.alarms.VariableManagerDialog
import de.jeanlucmakiola.clockula.ui.alarms.challengeText
import de.jeanlucmakiola.clockula.ui.alarms.conditionLabel
import de.jeanlucmakiola.clockula.ui.alarms.formatGlobalProgramExpression
import de.jeanlucmakiola.clockula.ui.alarms.globalActionLabel
import de.jeanlucmakiola.clockula.ui.alarms.priorityLabel
import de.jeanlucmakiola.clockula.ui.alarms.validationIssueLabel
import de.jeanlucmakiola.clockula.ui.blocks.CanvasBlockNode
import de.jeanlucmakiola.clockula.ui.blocks.GlobalRulePresetSheet
import de.jeanlucmakiola.clockula.ui.blocks.RuleSandboxSheet
import de.jeanlucmakiola.clockula.ui.blocks.ScratchBlockKind
import de.jeanlucmakiola.clockula.ui.blocks.ScratchBooleanBlock
import de.jeanlucmakiola.clockula.ui.blocks.ScratchCBlock
import de.jeanlucmakiola.clockula.ui.blocks.ScratchCanvas2D
import de.jeanlucmakiola.clockula.ui.blocks.ScratchHatBlock
import de.jeanlucmakiola.clockula.ui.blocks.ScratchPaletteBlockSpec
import de.jeanlucmakiola.clockula.ui.blocks.ScratchPaletteCategorySpec
import de.jeanlucmakiola.clockula.ui.blocks.ScratchPaletteDrawer
import de.jeanlucmakiola.clockula.ui.blocks.ScratchStackBlock
import de.jeanlucmakiola.clockula.ui.blocks.paletteOf
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChip
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChoiceRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveHint
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIconButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextField
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTopBar
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.appPredictiveBack
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalRepeatBlockColors
import de.jeanlucmakiola.floret.components.Position
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.SnackbarHost as MiuixSnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState as MiuixSnackbarHostState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup

/**
 * 「总闹钟高级自定义」主界面：
 * - Scratch 3.0 事件帽型入口 `当评估闹钟时`；
 * - 支持自动排版 / 自由 2D 缩放拖拽画布 / 混合表达式三模式自由切换；
 * - 支持变量声明、动态条件分支（含优先策略 FORCE_OVERRIDE / IF_UNSET）、14 种动作积木、
 *   内置预设库、只读沙盒测试器及 JSON 导入/导出。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalAlarmRulesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GlobalAlarmRulesViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val miuixSnackbarHost = remember { MiuixSnackbarHostState() }

    var showMenu by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }
    var showSandbox by remember { mutableStateOf(false) }
    var showVars by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var editingRuleCondition by remember { mutableStateOf<Pair<Int, RepeatCondition>?>(null) }
    var editingRuleMeta by remember { mutableStateOf<Pair<Int, GlobalStatement.IfThenElse>?>(null) }
    var editingAction by remember { mutableStateOf<Triple<Int?, Int, GlobalAction>?>(null) }

    val loaded = state as? GlobalAlarmRulesUiState.Loaded
    val feedbackText = loaded?.feedback?.let { fb ->
        stringResource(
            when (fb) {
                BlockFeedback.MAX_DEPTH_REACHED -> R.string.block_feedback_max_depth
                BlockFeedback.MAX_NODES_REACHED -> R.string.block_feedback_max_nodes
                BlockFeedback.TEMPLATE_SAVED -> R.string.block_feedback_template_saved
                BlockFeedback.TEMPLATE_UPDATED -> R.string.block_feedback_template_updated
                BlockFeedback.TEMPLATE_DELETED -> R.string.block_feedback_template_deleted
                BlockFeedback.PRESET_APPLIED -> R.string.block_feedback_preset_applied
                BlockFeedback.IMPORT_SUCCESS -> R.string.block_feedback_import_ok
                BlockFeedback.IMPORT_FAILED -> R.string.block_feedback_import_fail
                BlockFeedback.VAR_LIMIT_REACHED -> R.string.block_feedback_var_limit
                BlockFeedback.VAR_INVALID -> R.string.block_feedback_var_invalid
            },
        )
    }
    LaunchedEffect(loaded?.feedback, feedbackText) {
        if (loaded?.feedback != null && feedbackText != null) {
            if (isMiuix) miuixSnackbarHost.showSnackbar(feedbackText) else snackbarHostState.showSnackbar(feedbackText)
            viewModel.onConsumeFeedback()
        }
    }

    val presetLabel = stringResource(R.string.block_presets_title)
    val sandboxLabel = stringResource(R.string.block_sandbox_title)
    val varLabel = stringResource(R.string.block_vars_manage)
    val exportLabel = stringResource(R.string.block_export_json)
    val importLabel = stringResource(R.string.block_import_json)
    val clearLabel = stringResource(R.string.block_editor_clear_all)
    val jsonCopiedMsg = stringResource(R.string.block_export_copied)
    val newRuleName = stringResource(R.string.global_rule_unnamed)

    Scaffold(
        modifier = modifier.appPredictiveBack(onBack = onBack, enabled = true, visible = true),
        containerColor = if (isMiuix) MiuixTheme.colorScheme.background else MaterialTheme.colorScheme.surface,
        snackbarHost = {
            if (isMiuix) MiuixSnackbarHost(miuixSnackbarHost) else SnackbarHost(snackbarHostState)
        },
        topBar = {
            AdaptiveTopBar(
                title = stringResource(R.string.global_rules_title),
                onBack = onBack,
                backdrop = null,
                actions = {
                    AdaptiveIconButton(onClick = { showSandbox = true }, enabled = loaded != null) {
                        AdaptiveIcon(AppIcons.sandbox(), contentDescription = sandboxLabel)
                    }
                    AdaptiveIconButton(onClick = viewModel::onUndo, enabled = loaded?.canUndo == true) {
                        AdaptiveIcon(AppIcons.undo(), contentDescription = stringResource(R.string.block_editor_undo))
                    }
                    AdaptiveIconButton(onClick = viewModel::onRedo, enabled = loaded?.canRedo == true) {
                        AdaptiveIcon(AppIcons.redo(), contentDescription = stringResource(R.string.block_editor_redo))
                    }
                    Box {
                        AdaptiveIconButton(onClick = { showMenu = true }) {
                            AdaptiveIcon(AppIcons.moreVert(), contentDescription = stringResource(R.string.block_editor_more))
                        }
                        val items = listOf(presetLabel, varLabel, exportLabel, importLabel, clearLabel)
                        val dispatch: (String) -> Unit = { txt ->
                            showMenu = false
                            when (txt) {
                                presetLabel -> showPresets = true
                                varLabel -> showVars = true
                                exportLabel -> viewModel.exportJson()?.let { json ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("BetterClock Global Rules", json))
                                    scope.launch {
                                        if (isMiuix) miuixSnackbarHost.showSnackbar(jsonCopiedMsg)
                                        else snackbarHostState.showSnackbar(jsonCopiedMsg)
                                    }
                                }
                                importLabel -> {
                                    importText = ""
                                    showImport = true
                                }
                                clearLabel -> viewModel.onClearAll()
                            }
                        }
                        if (isMiuix) {
                            WindowListPopup(show = showMenu, onDismissRequest = { showMenu = false }) {
                                ListPopupColumn {
                                    items.forEachIndexed { idx, txt ->
                                        DropdownImpl(
                                            text = txt,
                                            optionSize = items.size,
                                            isSelected = false,
                                            index = idx,
                                            onSelectedIndexChange = { dispatch(txt) },
                                        )
                                    }
                                }
                            }
                        } else {
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                items.forEach { txt ->
                                    DropdownMenuItem(text = { Text(txt) }, onClick = { dispatch(txt) })
                                }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (loaded != null && loaded.viewMode != BlockEditorViewMode.EXPRESSION) {
                GlobalPaletteDrawer(
                    category = loaded.paletteCategory,
                    variables = loaded.program.variables,
                    defaultRuleName = newRuleName,
                    onCategorySelected = viewModel::onCategorySelected,
                    onAddStatement = viewModel::onAddStatement,
                    onAttachCondition = { cond ->
                        val idx = loaded.selectedRuleIndex
                        if (idx != null) {
                            viewModel.onAttachConditionToRule(idx, cond)
                        } else {
                            viewModel.onAddStatement(
                                GlobalStatement.IfThenElse(
                                    id = "rule-${System.nanoTime()}",
                                    ruleName = newRuleName,
                                    priority = RulePriority.FORCE_OVERRIDE,
                                    condition = cond,
                                    thenActions = listOf(GlobalStatement.Action(GlobalAction.SkipToday)),
                                ),
                            )
                        }
                    },
                )
            }
        },
    ) { padding ->
        if (loaded == null) return@Scaffold
        val colors = LocalRepeatBlockColors.current

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AdaptiveGroupCard {
                AdaptiveSwitchRow(
                    title = stringResource(R.string.global_rules_enable_title),
                    summary = stringResource(R.string.global_rules_enable_summary),
                    checked = loaded.program.enabled,
                    onCheckedChange = viewModel::onToggleEnabled,
                    position = Position.Alone,
                )
            }

            if (loaded.errors.isNotEmpty() || loaded.warnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.previewWarningContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        (loaded.errors + loaded.warnings).forEach { issue ->
                            AdaptiveText(validationIssueLabel(issue), color = colors.previewWarningOn)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AdaptiveChoiceRow(
                        options = BlockEditorViewMode.entries,
                        selected = loaded.viewMode,
                        label = { mode ->
                            stringResource(
                                when (mode) {
                                    BlockEditorViewMode.BLOCKS -> R.string.block_editor_view_blocks
                                    BlockEditorViewMode.CANVAS_2D -> R.string.block_editor_view_canvas
                                    BlockEditorViewMode.EXPRESSION -> R.string.block_editor_view_expression
                                },
                            )
                        },
                        onSelect = viewModel::onViewModeChanged,
                    )
                }
                AdaptiveText(
                    text = stringResource(R.string.block_editor_node_count, loaded.nodeCount, RepeatRuleLimits.MAX_NODES),
                    color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when (loaded.viewMode) {
                BlockEditorViewMode.BLOCKS -> {
                    ScratchHatBlock(
                        title = stringResource(R.string.block_hat_global_alarm),
                        fill = colors.eventsFill,
                        border = colors.eventsBorder,
                        textColor = colors.onBlockText,
                    )
                    if (loaded.program.statements.isEmpty()) {
                        AdaptiveHint(stringResource(R.string.global_rules_empty_hint))
                    } else {
                        loaded.program.statements.forEachIndexed { idx, stmt ->
                            when (stmt) {
                                is GlobalStatement.IfThenElse -> {
                                    val isSelected = loaded.selectedRuleIndex == idx
                                    ScratchCBlock(
                                        palette = paletteOf(stmt, colors),
                                        textColor = colors.onBlockText,
                                        isTarget = isSelected,
                                        snapHighlight = colors.snapHighlight,
                                        onHeaderClick = {
                                            viewModel.onSelectRule(if (isSelected) null else idx)
                                        },
                                        header = {
                                            AdaptiveText(
                                                text = (stmt.ruleName.ifBlank { newRuleName }) + " · " + priorityLabel(stmt.priority),
                                                color = colors.onBlockText,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f),
                                            )
                                            AdaptiveIconButton(
                                                onClick = { editingRuleMeta = idx to stmt },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                AdaptiveIcon(AppIcons.edit(), contentDescription = null, tint = colors.onBlockText, modifier = Modifier.size(15.dp))
                                            }
                                            if (idx > 0) {
                                                AdaptiveIconButton(onClick = { viewModel.onMoveStatement(idx, -1) }, modifier = Modifier.size(26.dp)) {
                                                    AdaptiveIcon(AppIcons.arrowUp(), contentDescription = null, tint = colors.onBlockText, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                            if (idx < loaded.program.statements.lastIndex) {
                                                AdaptiveIconButton(onClick = { viewModel.onMoveStatement(idx, 1) }, modifier = Modifier.size(26.dp)) {
                                                    AdaptiveIcon(AppIcons.arrowDown(), contentDescription = null, tint = colors.onBlockText, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                            AdaptiveIconButton(onClick = { viewModel.onDeleteStatement(idx) }, modifier = Modifier.size(26.dp)) {
                                                AdaptiveIcon(AppIcons.delete(), contentDescription = null, tint = colors.onBlockText, modifier = Modifier.size(15.dp))
                                            }
                                        },
                                        thenContent = {
                                            ScratchBooleanBlock(
                                                palette = paletteOf(stmt.condition, colors),
                                                textColor = colors.onBlockText,
                                                onClick = { editingRuleCondition = idx to stmt.condition },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                AdaptiveText(
                                                    text = conditionLabel(stmt.condition),
                                                    color = colors.onBlockText,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            stmt.thenActions.forEachIndexed { aIdx, actStmt ->
                                                GlobalStatementRow(
                                                    stmt = actStmt,
                                                    onClick = {
                                                        if (actStmt is GlobalStatement.Action) {
                                                            editingAction = Triple(idx, aIdx, actStmt.effect)
                                                        }
                                                    },
                                                    onDelete = { viewModel.onDeleteActionInRule(idx, aIdx) },
                                                )
                                            }
                                        },
                                    )
                                }
                                else -> GlobalStatementRow(
                                    stmt = stmt,
                                    onClick = {
                                        if (stmt is GlobalStatement.Action) {
                                            editingAction = Triple(null, idx, stmt.effect)
                                        }
                                    },
                                    onDelete = { viewModel.onDeleteStatement(idx) },
                                )
                            }
                        }
                    }
                }
                BlockEditorViewMode.CANVAS_2D -> {
                    val nodes = buildGlobalCanvasNodes(loaded, newRuleName, viewModel)
                    ScratchCanvas2D(nodes = nodes, onSnapNode = { _, _ -> })
                }
                BlockEditorViewMode.EXPRESSION -> {
                    val expr = formatGlobalProgramExpression(loaded.program.statements)
                    ScratchHatBlock(
                        title = stringResource(R.string.block_hat_global_alarm),
                        fill = colors.eventsFill,
                        border = colors.eventsBorder,
                        textColor = colors.onBlockText,
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isMiuix) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AdaptiveText(
                            text = expr.ifBlank { stringResource(R.string.global_rules_empty_hint) },
                            style = (if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium)
                                .copy(fontFamily = FontFamily.Monospace),
                            color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            AdaptiveHint(stringResource(R.string.global_rules_safety_note))
            Spacer(Modifier.height(24.dp))
        }
    }

    editingRuleCondition?.let { (ruleIdx, cond) ->
        if (loaded != null) {
            RepeatBlockParamDialog(
                initial = cond,
                today = loaded.today,
                variables = loaded.program.variables,
                onConfirm = {
                    viewModel.onAttachConditionToRule(ruleIdx, it)
                    editingRuleCondition = null
                },
                onDismiss = { editingRuleCondition = null },
            )
        }
    }

    editingRuleMeta?.let { (ruleIdx, rule) ->
        var name by remember(rule) { mutableStateOf(rule.ruleName) }
        var priority by remember(rule) { mutableStateOf(rule.priority) }
        AdaptiveDialog(
            show = true,
            title = stringResource(R.string.global_rule_edit_meta),
            onDismissRequest = { editingRuleMeta = null },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.ok),
                    primary = true,
                    onClick = {
                        viewModel.onUpdateRule(ruleIdx, rule.copy(ruleName = name.trim(), priority = priority))
                        editingRuleMeta = null
                    },
                )
            },
            dismissButton = {
                AdaptiveTextButton(stringResource(android.R.string.cancel), onClick = { editingRuleMeta = null })
            },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdaptiveTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = stringResource(R.string.global_rule_name_hint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RulePriority.entries.forEach { p ->
                            AdaptiveChip(priority == p, priorityLabel(p), { priority = p })
                        }
                    }
                }
            },
        )
    }

    editingAction?.let { (ruleIdx, actionIdx, action) ->
        GlobalActionParamDialog(
            initial = action,
            onConfirm = { next ->
                viewModel.onUpdateAction(ruleIdx, actionIdx, next)
                editingAction = null
            },
            onDismiss = { editingAction = null },
        )
    }

    if (showPresets) {
        GlobalRulePresetSheet(
            onPick = { id, title -> viewModel.onApplyPreset(id, title) },
            onDismiss = { showPresets = false },
        )
    }

    if (showSandbox && loaded != null) {
        RuleSandboxSheet(
            today = loaded.today,
            holidays = loaded.holidays,
            globalProgram = loaded.program,
            alarms = loaded.alarms,
            onDismiss = { showSandbox = false },
        )
    }

    if (showVars && loaded != null) {
        VariableManagerDialog(
            variables = loaded.program.variables,
            onAdd = viewModel::onAddVariable,
            onDelete = viewModel::onDeleteVariable,
            onDismiss = { showVars = false },
        )
    }

    if (showImport) {
        AdaptiveDialog(
            show = true,
            title = importLabel,
            onDismissRequest = { showImport = false },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.ok),
                    primary = true,
                    enabled = importText.isNotBlank(),
                    onClick = {
                        viewModel.onImportJson(importText)
                        showImport = false
                    },
                )
            },
            dismissButton = {
                AdaptiveTextButton(stringResource(android.R.string.cancel), onClick = { showImport = false })
            },
            content = {
                AdaptiveTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = stringResource(R.string.block_import_json_hint),
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }
}

@Composable
private fun GlobalStatementRow(
    stmt: GlobalStatement,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalRepeatBlockColors.current
    val label = when (stmt) {
        is GlobalStatement.SetBoolVar -> "${stmt.name} := (${conditionLabel(stmt.value)})"
        is GlobalStatement.SetNumberVar -> "${stmt.name} := ..."
        is GlobalStatement.ChangeNumberVar -> "${stmt.name} += ..."
        is GlobalStatement.Action -> globalActionLabel(stmt.effect)
        is GlobalStatement.IfThenElse -> stmt.ruleName
    }
    ScratchStackBlock(palette = paletteOf(stmt, colors), onClick = onClick) {
        AdaptiveText(
            text = label,
            color = colors.onBlockText,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        AdaptiveIconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
            AdaptiveIcon(AppIcons.delete(), contentDescription = null, tint = colors.onBlockText, modifier = Modifier.size(15.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlobalActionParamDialog(
    initial: GlobalAction,
    onConfirm: (GlobalAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var working by remember(initial) { mutableStateOf(initial) }
    AdaptiveDialog(
        show = true,
        title = stringResource(R.string.block_editor_edit_params),
        onDismissRequest = onDismiss,
        confirmButton = {
            AdaptiveTextButton(stringResource(android.R.string.ok), primary = true, onClick = { onConfirm(working) })
        },
        dismissButton = {
            AdaptiveTextButton(stringResource(android.R.string.cancel), onClick = onDismiss)
        },
        content = {
            when (val a = working) {
                is GlobalAction.ShiftMinutes -> {
                    var txt by remember(a.deltaMinutes) { mutableStateOf(a.deltaMinutes.toString()) }
                    AdaptiveTextField(
                        value = txt,
                        onValueChange = {
                            txt = it
                            it.trim().toIntOrNull()
                                ?.coerceIn(-RepeatRuleLimits.MAX_SHIFT_MINUTES, RepeatRuleLimits.MAX_SHIFT_MINUTES)
                                ?.let { m -> working = GlobalAction.ShiftMinutes(m) }
                        },
                        label = stringResource(R.string.global_param_shift_hint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is GlobalAction.OverrideLabel -> {
                    AdaptiveTextField(
                        value = a.label,
                        onValueChange = { working = GlobalAction.OverrideLabel(it) },
                        label = stringResource(R.string.editor_label_placeholder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is GlobalAction.OverrideVibrate -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdaptiveChip(a.enabled, stringResource(R.string.global_action_vibrate_on), { working = GlobalAction.OverrideVibrate(true) })
                        AdaptiveChip(!a.enabled, stringResource(R.string.global_action_vibrate_off), { working = GlobalAction.OverrideVibrate(false) })
                    }
                }
                is GlobalAction.OverrideVolumeRamp -> {
                    var txt by remember(a.seconds) { mutableStateOf(a.seconds.toString()) }
                    AdaptiveTextField(txt, {
                        txt = it
                        it.trim().toIntOrNull()?.coerceIn(0, 60)?.let { s -> working = GlobalAction.OverrideVolumeRamp(s) }
                    }, label = stringResource(R.string.editor_volume_ramp), modifier = Modifier.fillMaxWidth())
                }
                is GlobalAction.OverrideSnoozeMinutes -> {
                    var txt by remember(a.minutes) { mutableStateOf(a.minutes.toString()) }
                    AdaptiveTextField(txt, {
                        txt = it
                        it.trim().toIntOrNull()?.coerceIn(1, 60)?.let { m -> working = GlobalAction.OverrideSnoozeMinutes(m) }
                    }, label = stringResource(R.string.editor_snooze_length), modifier = Modifier.fillMaxWidth())
                }
                is GlobalAction.OverrideSnoozeLimit -> {
                    var txt by remember(a.limit) { mutableStateOf(a.limit.toString()) }
                    AdaptiveTextField(txt, {
                        txt = it
                        it.trim().toIntOrNull()?.coerceIn(0, 10)?.let { n -> working = GlobalAction.OverrideSnoozeLimit(n) }
                    }, label = stringResource(R.string.editor_snooze_limit), modifier = Modifier.fillMaxWidth())
                }
                is GlobalAction.OverrideDismissChallenge -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DismissChallenge.entries.forEach { ch ->
                            AdaptiveChip(a.challenge == ch, challengeText(ch), { working = GlobalAction.OverrideDismissChallenge(ch) })
                        }
                    }
                }
                is GlobalAction.OverrideSilenceAfter -> {
                    var txt by remember(a.minutes) { mutableStateOf(a.minutes.toString()) }
                    AdaptiveTextField(txt, {
                        txt = it
                        it.trim().toIntOrNull()?.let { m -> working = GlobalAction.OverrideSilenceAfter(m) }
                    }, label = stringResource(R.string.settings_silence_after), modifier = Modifier.fillMaxWidth())
                }
                is GlobalAction.OverrideVolumeButtons -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VolumeButtonAction.entries.forEach { act ->
                            AdaptiveChip(a.action == act, act.name, { working = GlobalAction.OverrideVolumeButtons(act) })
                        }
                    }
                }
                else -> AdaptiveText(globalActionLabel(a))
            }
        },
    )
}

@Composable
private fun buildGlobalCanvasNodes(
    loaded: GlobalAlarmRulesUiState.Loaded,
    defaultRuleName: String,
    viewModel: GlobalAlarmRulesViewModel,
): List<CanvasBlockNode> {
    val colors = LocalRepeatBlockColors.current
    val out = mutableListOf<CanvasBlockNode>()
    var y = 24f
    out.add(
        CanvasBlockNode(
            key = "hat",
            label = stringResource(R.string.block_hat_global_alarm),
            kind = ScratchBlockKind.HAT,
            palette = de.jeanlucmakiola.clockula.ui.blocks.ScratchBlockPalette(colors.eventsFill, colors.eventsBorder),
            isContainer = false,
            isSelected = false,
            depth = 0,
            defaultPos = Offset(24f, y),
            canDelete = false,
            onTap = {},
            onDelete = {},
        ),
    )
    y += 96f
    loaded.program.statements.forEachIndexed { idx, stmt ->
        val lbl = when (stmt) {
            is GlobalStatement.IfThenElse -> (stmt.ruleName.ifBlank { defaultRuleName }) + " · " + priorityLabel(stmt.priority)
            is GlobalStatement.Action -> globalActionLabel(stmt.effect)
            is GlobalStatement.SetBoolVar -> "${stmt.name} := ..."
            is GlobalStatement.SetNumberVar -> "${stmt.name} := ..."
            is GlobalStatement.ChangeNumberVar -> "${stmt.name} += ..."
        }
        out.add(
            CanvasBlockNode(
                key = "s.$idx",
                label = lbl,
                kind = if (stmt is GlobalStatement.IfThenElse) ScratchBlockKind.C_BLOCK else ScratchBlockKind.STACK,
                palette = paletteOf(stmt, colors),
                isContainer = stmt is GlobalStatement.IfThenElse,
                isSelected = loaded.selectedRuleIndex == idx,
                depth = 1,
                defaultPos = Offset(40f, y),
                canDelete = true,
                onTap = { if (stmt is GlobalStatement.IfThenElse) viewModel.onSelectRule(idx) },
                onDelete = { viewModel.onDeleteStatement(idx) },
            ),
        )
        y += 88f
    }
    return out
}

@Composable
private fun GlobalPaletteDrawer(
    category: GlobalPaletteCategory,
    variables: List<AlarmVariableDecl>,
    defaultRuleName: String,
    onCategorySelected: (GlobalPaletteCategory) -> Unit,
    onAddStatement: (GlobalStatement) -> Unit,
    onAttachCondition: (RepeatCondition) -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val colors = LocalRepeatBlockColors.current
    val cats = listOf(
        ScratchPaletteCategorySpec(GlobalPaletteCategory.ACTIONS, stringResource(R.string.global_cat_actions), colors.actionsFill, colors.actionsBorder),
        ScratchPaletteCategorySpec(GlobalPaletteCategory.LOGIC, stringResource(R.string.block_editor_cat_logic), colors.logicContainer, colors.logicBorder),
        ScratchPaletteCategorySpec(GlobalPaletteCategory.ALARM_FILTER, stringResource(R.string.global_cat_alarm_filter), colors.actionsFill, colors.actionsBorder),
        ScratchPaletteCategorySpec(GlobalPaletteCategory.HOLIDAY, stringResource(R.string.block_editor_cat_holiday), colors.holidayContainer, colors.holidayBorder),
        ScratchPaletteCategorySpec(GlobalPaletteCategory.CALENDAR, stringResource(R.string.block_editor_cat_calendar), colors.calendarContainer, colors.calendarBorder),
        ScratchPaletteCategorySpec(GlobalPaletteCategory.VARIABLES, stringResource(R.string.block_cat_variables), colors.variablesFill, colors.variablesBorder),
    )

    val blocks: List<ScratchPaletteBlockSpec<() -> Unit>> = when (category) {
        GlobalPaletteCategory.LOGIC -> listOf(
            ScratchPaletteBlockSpec(
                stringResource(R.string.global_add_rule),
                ScratchBlockKind.C_BLOCK,
                colors.logicContainer,
                colors.logicBorder,
                {
                    onAddStatement(
                        GlobalStatement.IfThenElse(
                            id = "rule-${System.nanoTime()}",
                            ruleName = defaultRuleName,
                            priority = RulePriority.FORCE_OVERRIDE,
                            condition = RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_REST_DAY, StreakPosition.LAST_DAY),
                            thenActions = listOf(GlobalStatement.Action(GlobalAction.ShiftMinutes(30))),
                        ),
                    )
                },
            ),
            ScratchPaletteBlockSpec(
                stringResource(R.string.global_action_stop_matching),
                ScratchBlockKind.STACK,
                colors.logicContainer,
                colors.logicBorder,
                { onAddStatement(GlobalStatement.Action(GlobalAction.StopMatching)) },
            ),
        )
        GlobalPaletteCategory.ACTIONS -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.global_action_skip_today), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.SkipToday)) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_action_mute_only), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.MuteOnly)) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_shift), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.ShiftMinutes(30))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_action_disable_alarm), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.DisableUntilReenabled())) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_label), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideLabel(""))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_action_vibrate_off), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideVibrate(false))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_ramp), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideVolumeRamp(30))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_snooze_len), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideSnoozeMinutes(5))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_snooze_lim), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideSnoozeLimit(2))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_challenge), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideDismissChallenge(DismissChallenge.MATH))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_silence), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideSilenceAfter(5))) },
            ScratchPaletteBlockSpec(stringResource(R.string.global_add_volume_btn), ScratchBlockKind.STACK, colors.actionsFill, colors.actionsBorder) { onAddStatement(GlobalStatement.Action(GlobalAction.OverrideVolumeButtons(VolumeButtonAction.SNOOZE))) },
        )
        GlobalPaletteCategory.ALARM_FILTER -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.filter_time_before), ScratchBlockKind.BOOLEAN, colors.actionsFill, colors.actionsBorder) {
                onAttachCondition(RepeatCondition.AlarmTimeCompare(TimeCompareOp.BEFORE, TimeOfDay(8, 0)))
            },
            ScratchPaletteBlockSpec(stringResource(R.string.filter_label_contains), ScratchBlockKind.BOOLEAN, colors.actionsFill, colors.actionsBorder) {
                onAttachCondition(RepeatCondition.AlarmLabelMatch(LabelMatchMode.CONTAINS, ""))
            },
            ScratchPaletteBlockSpec(stringResource(R.string.block_alarm_kind_repeating), ScratchBlockKind.BOOLEAN, colors.actionsFill, colors.actionsBorder) {
                onAttachCondition(RepeatCondition.AlarmKindMatch(true))
            },
        )
        GlobalPaletteCategory.HOLIDAY -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.preset_last_workday_title), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder) {
                onAttachCondition(RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_WORKDAY, StreakPosition.LAST_DAY))
            },
            ScratchPaletteBlockSpec(stringResource(R.string.preset_last_rest_day_title), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder) {
                onAttachCondition(RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_REST_DAY, StreakPosition.LAST_DAY))
            },
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_holiday_makeup), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder) {
                onAttachCondition(RepeatCondition.HolidayState(HolidayMatcher.MAKEUP_WORKDAY))
            },
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_holiday_off), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder) {
                onAttachCondition(RepeatCondition.HolidayState(HolidayMatcher.STATUTORY_OFF_DAY))
            },
        )
        GlobalPaletteCategory.CALENDAR -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.block_date_offset_short), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder) {
                onAttachCondition(RepeatCondition.DateOffset(1, RepeatCondition.HolidayState(HolidayMatcher.STATUTORY_OFF_DAY)))
            },
            ScratchPaletteBlockSpec(stringResource(R.string.block_leap_year), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder) {
                onAttachCondition(RepeatCondition.LeapYear)
            },
        )
        GlobalPaletteCategory.VARIABLES -> variables.map { v ->
            if (v.type == VariableType.BOOLEAN) {
                ScratchPaletteBlockSpec("${v.name} := true", ScratchBlockKind.STACK, colors.variablesFill, colors.variablesBorder) {
                    onAddStatement(GlobalStatement.SetBoolVar(v.name, RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY)))
                }
            } else {
                ScratchPaletteBlockSpec("${v.name} += 1", ScratchBlockKind.STACK, colors.variablesFill, colors.variablesBorder) {
                    onAddStatement(GlobalStatement.ChangeNumberVar(v.name, NumberExpr.Literal(1)))
                }
            }
        }
    }

    ScratchPaletteDrawer(
        categories = cats,
        selectedCategory = category,
        onSelectCategory = onCategorySelected,
        blocks = blocks,
        onPickBlock = { it() },
        containerColor = if (isMiuix) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainer,
        textColor = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
        selectedBgColor = if (isMiuix) MiuixTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
