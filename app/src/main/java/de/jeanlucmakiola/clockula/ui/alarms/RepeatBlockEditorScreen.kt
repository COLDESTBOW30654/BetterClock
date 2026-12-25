package de.jeanlucmakiola.clockula.ui.alarms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ExperimentalMaterial3Api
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
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.CompareOp
import de.jeanlucmakiola.clockula.domain.repeat.DateMetricKind
import de.jeanlucmakiola.clockula.domain.repeat.DayKindFilter
import de.jeanlucmakiola.clockula.domain.repeat.HolidayMatcher
import de.jeanlucmakiola.clockula.domain.repeat.LeapMonthMode
import de.jeanlucmakiola.clockula.domain.repeat.LunarSpecialKind
import de.jeanlucmakiola.clockula.domain.repeat.MathOp
import de.jeanlucmakiola.clockula.domain.repeat.NumberExpr
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
import de.jeanlucmakiola.clockula.domain.repeat.StreakPosition
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import de.jeanlucmakiola.clockula.domain.repeat.WeekParityMode
import de.jeanlucmakiola.clockula.domain.repeat.WeekdayMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.WorkdayPeriod
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.blocks.CanvasBlockNode
import de.jeanlucmakiola.clockula.ui.blocks.RuleSandboxSheet
import de.jeanlucmakiola.clockula.ui.blocks.ScratchBlockKind
import de.jeanlucmakiola.clockula.ui.blocks.ScratchBooleanBlock
import de.jeanlucmakiola.clockula.ui.blocks.ScratchCBlock
import de.jeanlucmakiola.clockula.ui.blocks.ScratchCanvas2D
import de.jeanlucmakiola.clockula.ui.blocks.ScratchHatBlock
import de.jeanlucmakiola.clockula.ui.blocks.ScratchPaletteBlockSpec
import de.jeanlucmakiola.clockula.ui.blocks.ScratchPaletteCategorySpec
import de.jeanlucmakiola.clockula.ui.blocks.ScratchPaletteDrawer
import de.jeanlucmakiola.clockula.ui.blocks.SingleRulePresetSheet
import de.jeanlucmakiola.clockula.ui.blocks.paletteOf
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChip
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChoiceRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIconButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextField
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTopBar
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.appPredictiveBack
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalRepeatBlockColors
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.SnackbarHost as MiuixSnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState as MiuixSnackbarHostState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RepeatBlockEditorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RepeatBlockEditorViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val miuixSnackbarHost = remember { MiuixSnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showMenu by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }
    var showSandbox by remember { mutableStateOf(false) }
    var showVarDialog by remember { mutableStateOf(false) }
    var showSaveTemplate by remember { mutableStateOf(false) }
    var showOverwriteTemplate by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var templateName by remember { mutableStateOf("") }
    var editingNode by remember { mutableStateOf<Pair<List<Int>, RepeatCondition>?>(null) }

    LaunchedEffect(state) {
        if (state is RepeatBlockEditorUiState.Gone) onBack()
    }

    val loaded = state as? RepeatBlockEditorUiState.Loaded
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

    val copiedMessage = stringResource(R.string.block_editor_expression_copied)
    val presetLabel = stringResource(R.string.block_presets_title)
    val sandboxLabel = stringResource(R.string.block_sandbox_title)
    val varLabel = stringResource(R.string.block_vars_manage)
    val exportLabel = stringResource(R.string.block_export_json)
    val importLabel = stringResource(R.string.block_import_json)
    val saveLabel = stringResource(R.string.block_editor_save_template)
    val overwriteLabel = stringResource(R.string.block_editor_overwrite_template)
    val clearLabel = stringResource(R.string.block_editor_clear_all)
    val hasTemplates = loaded != null && loaded.templates.isNotEmpty()
    val jsonCopiedMsg = stringResource(R.string.block_export_copied)

    Scaffold(
        modifier = modifier.appPredictiveBack(onBack = onBack, enabled = true, visible = true),
        containerColor = if (isMiuix) MiuixTheme.colorScheme.background else MaterialTheme.colorScheme.surface,
        snackbarHost = {
            if (isMiuix) MiuixSnackbarHost(miuixSnackbarHost) else SnackbarHost(snackbarHostState)
        },
        topBar = {
            AdaptiveTopBar(
                title = stringResource(R.string.block_editor_title),
                onBack = onBack,
                backdrop = null,
                actions = {
                    AdaptiveIconButton(
                        onClick = { showSandbox = true },
                        enabled = loaded != null,
                    ) {
                        AdaptiveIcon(AppIcons.sandbox(), contentDescription = sandboxLabel)
                    }
                    AdaptiveIconButton(
                        onClick = viewModel::onUndo,
                        enabled = loaded?.canUndo == true,
                    ) {
                        AdaptiveIcon(AppIcons.undo(), contentDescription = stringResource(R.string.block_editor_undo))
                    }
                    AdaptiveIconButton(
                        onClick = viewModel::onRedo,
                        enabled = loaded?.canRedo == true,
                    ) {
                        AdaptiveIcon(AppIcons.redo(), contentDescription = stringResource(R.string.block_editor_redo))
                    }
                    Box {
                        AdaptiveIconButton(onClick = { showMenu = true }) {
                            AdaptiveIcon(AppIcons.moreVert(), contentDescription = stringResource(R.string.block_editor_more))
                        }
                        val menuActions = buildList {
                            add(presetLabel)
                            add(varLabel)
                            add(exportLabel)
                            add(importLabel)
                            add(saveLabel)
                            if (hasTemplates) add(overwriteLabel)
                            add(clearLabel)
                        }
                        val dispatchMenu: (String) -> Unit = { item ->
                            showMenu = false
                            when (item) {
                                presetLabel -> showPresets = true
                                varLabel -> showVarDialog = true
                                exportLabel -> viewModel.exportRuleJson()?.let { json ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("BetterClock Rule JSON", json))
                                    scope.launch {
                                        if (isMiuix) miuixSnackbarHost.showSnackbar(jsonCopiedMsg)
                                        else snackbarHostState.showSnackbar(jsonCopiedMsg)
                                    }
                                }
                                importLabel -> {
                                    importJsonText = ""
                                    showImportDialog = true
                                }
                                saveLabel -> {
                                    templateName = ""
                                    showSaveTemplate = true
                                }
                                overwriteLabel -> showOverwriteTemplate = true
                                clearLabel -> viewModel.onClearAll()
                            }
                        }
                        if (isMiuix) {
                            WindowListPopup(show = showMenu, onDismissRequest = { showMenu = false }) {
                                ListPopupColumn {
                                    menuActions.forEachIndexed { idx, txt ->
                                        DropdownImpl(
                                            text = txt,
                                            optionSize = menuActions.size,
                                            isSelected = false,
                                            index = idx,
                                            onSelectedIndexChange = { dispatchMenu(txt) },
                                        )
                                    }
                                }
                            }
                        } else {
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                menuActions.forEach { txt ->
                                    DropdownMenuItem(text = { Text(txt) }, onClick = { dispatchMenu(txt) })
                                }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (loaded != null && loaded.viewMode != BlockEditorViewMode.EXPRESSION) {
                SingleBlockPaletteDrawer(
                    category = loaded.paletteCategory,
                    today = loaded.today,
                    variables = loaded.variables,
                    onCategorySelected = viewModel::onPaletteCategorySelected,
                    onAddBlock = { block -> viewModel.onAddBlock(block) },
                )
            }
        },
    ) { padding ->
        if (loaded == null) return@Scaffold
        val reduceMotion = rememberReduceMotion()
        val colors = LocalRepeatBlockColors.current
        val expressionText = formatExpressionTree(loaded.root)
        val targetLabel = if (loaded.selectedContainerPath.isEmpty()) {
            stringResource(R.string.block_editor_target_root)
        } else {
            val targetNode = RepeatBlockEditorViewModel.findAtPath(loaded.root, loaded.selectedContainerPath)
            targetNode?.let { conditionLabel(it) } ?: stringResource(R.string.block_editor_target_root)
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 三模式切换栏（自动排版 / 2D 自由画布 / 混合表达式）+ 节点计数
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
                    text = stringResource(
                        R.string.block_editor_node_count,
                        loaded.nodeCount,
                        RepeatRuleLimits.MAX_NODES,
                    ),
                    style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.labelMedium,
                    color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            BlockPreviewCard(loaded = loaded)

            when (loaded.viewMode) {
                BlockEditorViewMode.BLOCKS -> {
                    AdaptiveText(
                        text = stringResource(R.string.block_editor_target_container, targetLabel),
                        style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.labelMedium,
                        color = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
                    )
                    val containerModifier = if (reduceMotion) Modifier else Modifier.animateContentSize()
                    Column(modifier = containerModifier.fillMaxWidth()) {
                        ScratchHatBlock(
                            title = stringResource(R.string.block_hat_single_alarm),
                            fill = colors.eventsFill,
                            border = colors.eventsBorder,
                            textColor = colors.onBlockText,
                        )
                        Spacer(Modifier.height(2.dp))
                        ScratchConditionTree(
                            node = loaded.root,
                            path = emptyList(),
                            siblingCount = 1,
                            selectedContainerPath = loaded.selectedContainerPath,
                            onSelectContainer = viewModel::onSelectContainer,
                            onEditNode = { p, n -> editingNode = p to n },
                            onDeleteNode = viewModel::onDeleteNode,
                            onMoveSibling = viewModel::onMoveSibling,
                            onMoveOut = { srcPath ->
                                if (srcPath.size >= 2) {
                                    viewModel.onMoveNodeIntoContainer(srcPath, srcPath.dropLast(2))
                                }
                            },
                        )
                    }
                }
                BlockEditorViewMode.CANVAS_2D -> {
                    val nodes = buildConditionCanvasNodes(
                        root = loaded.root,
                        selectedContainerPath = loaded.selectedContainerPath,
                        onSelectContainer = viewModel::onSelectContainer,
                        onEditNode = { p, n -> editingNode = p to n },
                        onDeleteNode = viewModel::onDeleteNode,
                    )
                    ScratchCanvas2D(
                        nodes = nodes,
                        onSnapNode = { srcKey, dstKey ->
                            val src = parsePathKey(srcKey)
                            val dst = parsePathKey(dstKey)
                            if (src != null && dst != null) {
                                viewModel.onMoveNodeIntoContainer(src, dst)
                            }
                        },
                    )
                }
                BlockEditorViewMode.EXPRESSION -> {
                    ScratchHatBlock(
                        title = stringResource(R.string.block_hat_single_alarm),
                        fill = colors.eventsFill,
                        border = colors.eventsBorder,
                        textColor = colors.onBlockText,
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isMiuix) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AdaptiveText(
                                text = expressionText,
                                style = (if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium)
                                    .copy(fontFamily = FontFamily.Monospace),
                                color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                            )
                            AdaptiveTextButton(
                                text = stringResource(R.string.block_editor_copy_expression),
                                primary = true,
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("BetterClock Rule", expressionText))
                                    scope.launch {
                                        if (isMiuix) miuixSnackbarHost.showSnackbar(copiedMessage)
                                        else snackbarHostState.showSnackbar(copiedMessage)
                                    }
                                },
                                modifier = Modifier.align(Alignment.End),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    editingNode?.let { (path, node) ->
        if (loaded != null) {
            RepeatBlockParamDialog(
                initial = node,
                today = loaded.today,
                variables = loaded.variables,
                onConfirm = { replacement ->
                    viewModel.onUpdateNode(path, replacement)
                    editingNode = null
                },
                onDismiss = { editingNode = null },
            )
        }
    }

    if (showPresets) {
        SingleRulePresetSheet(
            onPick = { viewModel.onApplyPreset(it) },
            onDismiss = { showPresets = false },
        )
    }

    if (showSandbox && loaded != null) {
        RuleSandboxSheet(
            today = loaded.today,
            holidays = loaded.holidayResolver,
            singleRule = RepeatRule.Custom(loaded.root, loaded.variables),
            onDismiss = { showSandbox = false },
        )
    }

    if (showVarDialog && loaded != null) {
        VariableManagerDialog(
            variables = loaded.variables,
            onAdd = viewModel::onAddVariable,
            onDelete = viewModel::onDeleteVariable,
            onDismiss = { showVarDialog = false },
        )
    }

    if (showImportDialog) {
        AdaptiveDialog(
            show = true,
            title = importLabel,
            onDismissRequest = { showImportDialog = false },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.ok),
                    primary = true,
                    enabled = importJsonText.isNotBlank(),
                    onClick = {
                        viewModel.onImportRuleJson(importJsonText)
                        showImportDialog = false
                    },
                )
            },
            dismissButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = { showImportDialog = false },
                )
            },
            content = {
                AdaptiveTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = stringResource(R.string.block_import_json_hint),
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }

    if (showSaveTemplate) {
        AdaptiveDialog(
            show = true,
            title = saveLabel,
            onDismissRequest = { showSaveTemplate = false },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.ok),
                    primary = true,
                    onClick = {
                        viewModel.onSaveAsTemplate(templateName)
                        showSaveTemplate = false
                    },
                    enabled = templateName.isNotBlank(),
                )
            },
            dismissButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = { showSaveTemplate = false },
                )
            },
            content = {
                AdaptiveTextField(
                    value = templateName,
                    onValueChange = { templateName = it },
                    label = stringResource(R.string.repeat_mode_template_name_label),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }

    if (showOverwriteTemplate && loaded != null) {
        AdaptiveDialog(
            show = true,
            title = overwriteLabel,
            onDismissRequest = { showOverwriteTemplate = false },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = { showOverwriteTemplate = false },
                )
            },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    loaded.templates.forEach { tmpl: RepeatTemplate ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isMiuix) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.onOverwriteTemplate(tmpl)
                                    showOverwriteTemplate = false
                                },
                        ) {
                            AdaptiveText(
                                text = tmpl.name,
                                style = if (isMiuix) MiuixTheme.textStyles.body1 else MaterialTheme.typography.bodyLarge,
                                color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
internal fun VariableManagerDialog(
    variables: List<AlarmVariableDecl>,
    onAdd: (String, VariableType, Boolean, Int) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(VariableType.NUMBER) }
    var initNum by remember { mutableStateOf("0") }
    var initBool by remember { mutableStateOf(false) }

    AdaptiveDialog(
        show = true,
        title = stringResource(R.string.block_vars_manage),
        onDismissRequest = onDismiss,
        confirmButton = {
            AdaptiveTextButton(
                text = stringResource(R.string.action_ok),
                primary = true,
                onClick = onDismiss,
            )
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdaptiveChip(type == VariableType.NUMBER, stringResource(R.string.var_type_number), { type = VariableType.NUMBER })
                    AdaptiveChip(type == VariableType.BOOLEAN, stringResource(R.string.var_type_boolean), { type = VariableType.BOOLEAN })
                }
                AdaptiveTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.var_name_hint),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type == VariableType.NUMBER) {
                    AdaptiveTextField(
                        value = initNum,
                        onValueChange = { initNum = it },
                        label = stringResource(R.string.var_init_value),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AdaptiveChip(!initBool, "false", { initBool = false })
                        AdaptiveChip(initBool, "true", { initBool = true })
                    }
                }
                AdaptiveTextButton(
                    text = stringResource(R.string.var_add_button),
                    primary = true,
                    enabled = name.isNotBlank(),
                    onClick = {
                        onAdd(name.trim(), type, initBool, initNum.trim().toIntOrNull() ?: 0)
                        name = ""
                    },
                )
                variables.forEach { v ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val initStr = if (v.type == VariableType.BOOLEAN) v.initialBool.toString() else v.initialNumber.toString()
                        AdaptiveText("${v.name} (${v.type.name}) = $initStr", modifier = Modifier.weight(1f))
                        AdaptiveIconButton(onClick = { onDelete(v.name) }) {
                            AdaptiveIcon(AppIcons.delete(), contentDescription = stringResource(R.string.block_editor_delete_block))
                        }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockPreviewCard(loaded: RepeatBlockEditorUiState.Loaded) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val blockColors = LocalRepeatBlockColors.current
    val hasIssues = loaded.errors.isNotEmpty() || loaded.warnings.isNotEmpty() || loaded.preview.isEmpty()
    val containerColor = if (hasIssues) {
        blockColors.previewWarningContainer
    } else if (isMiuix) {
        MiuixTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val textColor = if (hasIssues) blockColors.previewWarningOn else MaterialTheme.colorScheme.onSurface
    val chipSurface = if (isMiuix) MiuixTheme.colorScheme.surface else MaterialTheme.colorScheme.surface
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }

    Surface(shape = RoundedCornerShape(16.dp), color = containerColor, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AdaptiveText(
                text = stringResource(R.string.editor_repeat_preview_title),
                fontWeight = FontWeight.Medium,
                color = textColor,
            )
            if (loaded.preview.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdaptiveIcon(AppIcons.warning(), contentDescription = null, tint = textColor, modifier = Modifier.size(18.dp))
                    AdaptiveText(stringResource(R.string.editor_repeat_preview_empty), color = textColor)
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    loaded.preview.forEach { occ ->
                        val suffix = occ.dayStatus.holidayName?.let { " ($it)" }.orEmpty()
                        AdaptiveText(
                            text = occ.date.format(dateFormatter) + suffix,
                            color = textColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(chipSurface.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            (loaded.errors + loaded.warnings).forEach { issue ->
                AdaptiveText(validationIssueLabel(issue), color = textColor)
            }
        }
    }
}

@Composable
internal fun ScratchConditionTree(
    node: RepeatCondition,
    path: List<Int>,
    siblingCount: Int,
    selectedContainerPath: List<Int>,
    onSelectContainer: (List<Int>) -> Unit,
    onEditNode: (List<Int>, RepeatCondition) -> Unit,
    onDeleteNode: (List<Int>) -> Unit,
    onMoveSibling: (List<Int>, Int) -> Unit,
    onMoveOut: (List<Int>) -> Unit,
) {
    val colors = LocalRepeatBlockColors.current
    val palette = paletteOf(node, colors)
    val index = path.lastOrNull() ?: 0
    val isContainer = RepeatBlockEditorViewModel.isContainerNode(node)
    val isTarget = isContainer && path == selectedContainerPath

    val headerActions: @Composable () -> Unit = {
        if (isContainer) {
            AdaptiveIconButton(onClick = { onSelectContainer(path) }, modifier = Modifier.size(28.dp)) {
                AdaptiveIcon(AppIcons.add(), contentDescription = stringResource(R.string.block_editor_select_target), tint = colors.onBlockText, modifier = Modifier.size(16.dp))
            }
        }
        AdaptiveIconButton(onClick = { onEditNode(path, node) }, modifier = Modifier.size(28.dp)) {
            AdaptiveIcon(AppIcons.edit(), contentDescription = stringResource(R.string.block_editor_edit_params), tint = colors.onBlockText, modifier = Modifier.size(15.dp))
        }
        if (path.isNotEmpty() && index > 0) {
            AdaptiveIconButton(onClick = { onMoveSibling(path, -1) }, modifier = Modifier.size(26.dp)) {
                AdaptiveIcon(AppIcons.arrowUp(), contentDescription = stringResource(R.string.block_editor_move_up), tint = colors.onBlockText, modifier = Modifier.size(15.dp))
            }
        }
        if (path.isNotEmpty() && index < siblingCount - 1) {
            AdaptiveIconButton(onClick = { onMoveSibling(path, 1) }, modifier = Modifier.size(26.dp)) {
                AdaptiveIcon(AppIcons.arrowDown(), contentDescription = stringResource(R.string.block_editor_move_down), tint = colors.onBlockText, modifier = Modifier.size(15.dp))
            }
        }
        if (path.size >= 2) {
            AdaptiveIconButton(onClick = { onMoveOut(path) }, modifier = Modifier.size(26.dp)) {
                AdaptiveIcon(AppIcons.output(), contentDescription = stringResource(R.string.block_editor_move_out), tint = colors.onBlockText, modifier = Modifier.size(15.dp))
            }
        }
        if (path.isNotEmpty()) {
            AdaptiveIconButton(onClick = { onDeleteNode(path) }, modifier = Modifier.size(26.dp)) {
                AdaptiveIcon(AppIcons.delete(), contentDescription = stringResource(R.string.block_editor_delete_block), tint = colors.onBlockText, modifier = Modifier.size(15.dp))
            }
        }
    }

    if (isContainer) {
        val childrenOf: (List<RepeatCondition>, List<Int>) -> @Composable () -> Unit = { list, base ->
            {
                if (list.isEmpty()) {
                    AdaptiveText(
                        text = stringResource(R.string.block_editor_empty_container),
                        color = colors.onBlockText.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.slotFill)
                            .clickable { onSelectContainer(path) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                } else {
                    list.forEachIndexed { idx, child ->
                        ScratchConditionTree(
                            node = child,
                            path = base + idx,
                            siblingCount = list.size,
                            selectedContainerPath = selectedContainerPath,
                            onSelectContainer = onSelectContainer,
                            onEditNode = onEditNode,
                            onDeleteNode = onDeleteNode,
                            onMoveSibling = onMoveSibling,
                            onMoveOut = onMoveOut,
                        )
                    }
                }
            }
        }
        ScratchCBlock(
            palette = palette,
            textColor = colors.onBlockText,
            isTarget = isTarget,
            snapHighlight = colors.snapHighlight,
            onHeaderClick = { onSelectContainer(path) },
            header = {
                AdaptiveText(
                    text = conditionLabel(node),
                    color = colors.onBlockText,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                headerActions()
            },
            middleLabel = if (node is RepeatCondition.IfThenElse) stringResource(R.string.block_else) else null,
            thenContent = {
                when (node) {
                    is RepeatCondition.AllOf -> childrenOf(node.children, path)()
                    is RepeatCondition.AnyOf -> childrenOf(node.children, path)()
                    is RepeatCondition.Xor -> childrenOf(node.children, path)()
                    is RepeatCondition.AtLeastN -> childrenOf(node.children, path)()
                    is RepeatCondition.Not -> ScratchConditionTree(
                        node.child, path + 0, 1, selectedContainerPath, onSelectContainer, onEditNode, onDeleteNode, onMoveSibling, onMoveOut,
                    )
                    is RepeatCondition.DateOffset -> ScratchConditionTree(
                        node.condition, path + 0, 1, selectedContainerPath, onSelectContainer, onEditNode, onDeleteNode, onMoveSibling, onMoveOut,
                    )
                    is RepeatCondition.IfThenElse -> {
                        ScratchConditionTree(
                            node.condition, path + 0, 1, selectedContainerPath, onSelectContainer, onEditNode, onDeleteNode, onMoveSibling, onMoveOut,
                        )
                        ScratchConditionTree(
                            node.thenBranch, path + 1, 1, selectedContainerPath, onSelectContainer, onEditNode, onDeleteNode, onMoveSibling, onMoveOut,
                        )
                    }
                    else -> Unit
                }
            },
            elseContent = if (node is RepeatCondition.IfThenElse) {
                {
                    ScratchConditionTree(
                        node.elseBranch, path + 2, 1, selectedContainerPath, onSelectContainer, onEditNode, onDeleteNode, onMoveSibling, onMoveOut,
                    )
                }
            } else {
                null
            },
        )
    } else {
        ScratchBooleanBlock(
            palette = palette,
            textColor = colors.onBlockText,
            onClick = { onEditNode(path, node) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            AdaptiveText(
                text = conditionLabel(node),
                color = colors.onBlockText,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            headerActions()
        }
    }
}

@Composable
private fun buildConditionCanvasNodes(
    root: RepeatCondition,
    selectedContainerPath: List<Int>,
    onSelectContainer: (List<Int>) -> Unit,
    onEditNode: (List<Int>, RepeatCondition) -> Unit,
    onDeleteNode: (List<Int>) -> Unit,
): List<CanvasBlockNode> {
    val colors = LocalRepeatBlockColors.current
    data class RawNode(
        val key: String,
        val node: RepeatCondition,
        val path: List<Int>,
        val isContainer: Boolean,
        val depth: Int,
        val y: Float,
    )
    val raw = mutableListOf<RawNode>()
    var y = 100f
    fun walk(node: RepeatCondition, path: List<Int>, depth: Int) {
        val isContainer = RepeatBlockEditorViewModel.isContainerNode(node)
        val key = if (path.isEmpty()) "root" else path.joinToString(".")
        raw.add(RawNode(key, node, path, isContainer, depth, y))
        y += 88f
        when (node) {
            is RepeatCondition.AllOf -> node.children.forEachIndexed { i, c -> walk(c, path + i, depth + 1) }
            is RepeatCondition.AnyOf -> node.children.forEachIndexed { i, c -> walk(c, path + i, depth + 1) }
            is RepeatCondition.Xor -> node.children.forEachIndexed { i, c -> walk(c, path + i, depth + 1) }
            is RepeatCondition.AtLeastN -> node.children.forEachIndexed { i, c -> walk(c, path + i, depth + 1) }
            is RepeatCondition.Not -> walk(node.child, path + 0, depth + 1)
            is RepeatCondition.DateOffset -> walk(node.condition, path + 0, depth + 1)
            is RepeatCondition.IfThenElse -> {
                walk(node.condition, path + 0, depth + 1)
                walk(node.thenBranch, path + 1, depth + 1)
                walk(node.elseBranch, path + 2, depth + 1)
            }
            else -> Unit
        }
    }
    walk(root, emptyList(), 0)
    return raw.map { item ->
        val kind = when {
            item.node is RepeatCondition.IfThenElse -> ScratchBlockKind.E_BLOCK
            item.isContainer -> ScratchBlockKind.C_BLOCK
            else -> ScratchBlockKind.BOOLEAN
        }
        CanvasBlockNode(
            key = item.key,
            label = conditionLabel(item.node),
            kind = kind,
            palette = paletteOf(item.node, colors),
            isContainer = item.isContainer,
            isSelected = item.isContainer && item.path == selectedContainerPath,
            depth = item.depth,
            defaultPos = Offset(24f + item.depth * 44f, item.y),
            canDelete = item.path.isNotEmpty(),
            onTap = { if (item.isContainer) onSelectContainer(item.path) else onEditNode(item.path, item.node) },
            onDelete = { onDeleteNode(item.path) },
        )
    }
}

private fun parsePathKey(key: String): List<Int>? {
    if (key == "root") return emptyList()
    return key.split('.').mapNotNull { it.toIntOrNull() }
}

@Composable
private fun SingleBlockPaletteDrawer(
    category: BlockPaletteCategory,
    today: LocalDate,
    variables: List<AlarmVariableDecl>,
    onCategorySelected: (BlockPaletteCategory) -> Unit,
    onAddBlock: (RepeatCondition) -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val colors = LocalRepeatBlockColors.current
    val cats = listOf(
        ScratchPaletteCategorySpec(BlockPaletteCategory.LOGIC, stringResource(R.string.block_editor_cat_logic), colors.logicContainer, colors.logicBorder),
        ScratchPaletteCategorySpec(BlockPaletteCategory.WEEKDAY, stringResource(R.string.block_editor_cat_weekday), colors.weekdayContainer, colors.weekdayBorder),
        ScratchPaletteCategorySpec(BlockPaletteCategory.HOLIDAY, stringResource(R.string.block_editor_cat_holiday), colors.holidayContainer, colors.holidayBorder),
        ScratchPaletteCategorySpec(BlockPaletteCategory.CALENDAR, stringResource(R.string.block_editor_cat_calendar), colors.calendarContainer, colors.calendarBorder),
        ScratchPaletteCategorySpec(BlockPaletteCategory.LUNAR, stringResource(R.string.block_editor_cat_lunar), colors.lunarContainer, colors.lunarBorder),
        ScratchPaletteCategorySpec(BlockPaletteCategory.OPERATORS, stringResource(R.string.block_cat_operators), colors.operatorsFill, colors.operatorsBorder),
        ScratchPaletteCategorySpec(BlockPaletteCategory.VARIABLES, stringResource(R.string.block_cat_variables), colors.variablesFill, colors.variablesBorder),
    )
    val blocks: List<ScratchPaletteBlockSpec<RepeatCondition>> = when (category) {
        BlockPaletteCategory.LOGIC -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_and), ScratchBlockKind.C_BLOCK, colors.logicContainer, colors.logicBorder, RepeatCondition.AllOf(emptyList())),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_or), ScratchBlockKind.C_BLOCK, colors.logicContainer, colors.logicBorder, RepeatCondition.AnyOf(emptyList())),
            ScratchPaletteBlockSpec(stringResource(R.string.block_xor), ScratchBlockKind.C_BLOCK, colors.logicContainer, colors.logicBorder, RepeatCondition.Xor(emptyList())),
            ScratchPaletteBlockSpec(stringResource(R.string.block_at_least_short), ScratchBlockKind.C_BLOCK, colors.logicContainer, colors.logicBorder, RepeatCondition.AtLeastN(2, emptyList())),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_not), ScratchBlockKind.C_BLOCK, colors.logicContainer, colors.logicBorder, RepeatCondition.Not(RepeatCondition.AllOf(emptyList()))),
            ScratchPaletteBlockSpec(
                stringResource(R.string.block_if_then_else),
                ScratchBlockKind.E_BLOCK,
                colors.logicContainer,
                colors.logicBorder,
                RepeatCondition.IfThenElse(
                    RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY),
                    RepeatCondition.DaysOfWeek(RepeatDays.WEEKDAYS),
                    RepeatCondition.DaysOfWeek(RepeatDays.WEEKENDS),
                ),
            ),
        )
        BlockPaletteCategory.WEEKDAY -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_weekday), ScratchBlockKind.BOOLEAN, colors.weekdayContainer, colors.weekdayBorder, RepeatCondition.DaysOfWeek(RepeatDays.WEEKDAYS)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_every_n_weeks), ScratchBlockKind.BOOLEAN, colors.weekdayContainer, colors.weekdayBorder, RepeatCondition.EveryNWeeks(today, 2, RepeatDays.WEEKDAYS)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_odd_week), ScratchBlockKind.BOOLEAN, colors.weekdayContainer, colors.weekdayBorder, RepeatCondition.WeekParity(WeekParityMode.ODD_WEEK)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_even_week), ScratchBlockKind.BOOLEAN, colors.weekdayContainer, colors.weekdayBorder, RepeatCondition.WeekParity(WeekParityMode.EVEN_WEEK)),
        )
        BlockPaletteCategory.HOLIDAY -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.preset_last_workday_title), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_WORKDAY, StreakPosition.LAST_DAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.preset_last_rest_day_title), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_REST_DAY, StreakPosition.LAST_DAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.streak_first_workday_short), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_WORKDAY, StreakPosition.FIRST_DAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.streak_nth_workday_short), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_WORKDAY, StreakPosition.NTH_FROM_START, 3)),
            ScratchPaletteBlockSpec(stringResource(R.string.workday_in_week_short), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.WorkdayPositionInPeriod(WorkdayPeriod.WEEK, 1, fromEnd = true)),
            ScratchPaletteBlockSpec(stringResource(R.string.workday_in_month_short), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.WorkdayPositionInPeriod(WorkdayPeriod.MONTH, 1, fromEnd = true)),
            ScratchPaletteBlockSpec(stringResource(R.string.workday_weekday_short), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.WorkdayWithWeekday(DayKindFilter.SMART_WORKDAY, RepeatDays.of(DayOfWeek.WEDNESDAY), WeekdayMatchMode.ON_DAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_holiday_smart_work), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_holiday_smart_rest), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.HolidayState(HolidayMatcher.SMART_REST_DAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_holiday_off), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.HolidayState(HolidayMatcher.STATUTORY_OFF_DAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_holiday_makeup), ScratchBlockKind.BOOLEAN, colors.holidayContainer, colors.holidayBorder, RepeatCondition.HolidayState(HolidayMatcher.MAKEUP_WORKDAY)),
        )
        BlockPaletteCategory.CALENDAR -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.block_date_offset_short), ScratchBlockKind.C_BLOCK, colors.calendarContainer, colors.calendarBorder, RepeatCondition.DateOffset(1, RepeatCondition.HolidayState(HolidayMatcher.STATUTORY_OFF_DAY))),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_every_n_days), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.EveryNDays(today, 2)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_every_n_months), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.EveryNMonths(today, 1, today.dayOfMonth)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_days_of_month), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.DaysOfMonth(setOf(1), false)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_month_from_end_short), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.MonthDaysFromEnd(setOf(1))),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_nth_weekday), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.NthWeekdayOfMonth(1, DayOfWeek.MONDAY)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_exact_dates), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.ExactDates(setOf(today))),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_date_range), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.DateRange(today, today.plusDays(6))),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_months), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.MonthsOfYear(setOf(today.monthValue))),
            ScratchPaletteBlockSpec(stringResource(R.string.block_quarter_short), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.QuarterOfYear(setOf(1))),
            ScratchPaletteBlockSpec(stringResource(R.string.block_leap_year), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.LeapYear),
            ScratchPaletteBlockSpec(stringResource(R.string.block_yearly_date_short), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.YearlyDate(today.monthValue, today.dayOfMonth)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_day_of_year_short), ScratchBlockKind.BOOLEAN, colors.calendarContainer, colors.calendarBorder, RepeatCondition.DayOfYearRange(1, 31)),
        )
        BlockPaletteCategory.LUNAR -> listOf(
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_lunar), ScratchBlockKind.BOOLEAN, colors.lunarContainer, colors.lunarBorder, RepeatCondition.LunarDateMatch(emptySet(), setOf(1, 15), false, LeapMonthMode.REGULAR_ONLY)),
            ScratchPaletteBlockSpec(stringResource(R.string.lunar_special_eve), ScratchBlockKind.BOOLEAN, colors.lunarContainer, colors.lunarBorder, RepeatCondition.LunarSpecialDay(LunarSpecialKind.NEW_YEARS_EVE)),
            ScratchPaletteBlockSpec(stringResource(R.string.block_add_solar_term), ScratchBlockKind.BOOLEAN, colors.lunarContainer, colors.lunarBorder, RepeatCondition.SolarTermMatch(setOf(SolarTerm.START_OF_SPRING))),
            ScratchPaletteBlockSpec(stringResource(R.string.block_solar_term_offset_short), ScratchBlockKind.BOOLEAN, colors.lunarContainer, colors.lunarBorder, RepeatCondition.SolarTermOffset(SolarTerm.PURE_BRIGHTNESS, -1)),
        )
        BlockPaletteCategory.OPERATORS -> listOf(
            ScratchPaletteBlockSpec(
                stringResource(R.string.block_compare_streak_len),
                ScratchBlockKind.BOOLEAN,
                colors.operatorsFill,
                colors.operatorsBorder,
                RepeatCondition.CompareNumbers(
                    NumberExpr.DateMetric(DateMetricKind.STREAK_LENGTH),
                    CompareOp.GTE,
                    NumberExpr.Literal(6),
                ),
            ),
            ScratchPaletteBlockSpec(
                stringResource(R.string.block_compare_week_mod),
                ScratchBlockKind.BOOLEAN,
                colors.operatorsFill,
                colors.operatorsBorder,
                RepeatCondition.CompareNumbers(
                    NumberExpr.BinaryOp(MathOp.MOD, NumberExpr.DateMetric(DateMetricKind.ISO_WEEK_OF_YEAR), NumberExpr.Literal(2)),
                    CompareOp.EQ,
                    NumberExpr.Literal(1),
                ),
            ),
            ScratchPaletteBlockSpec(
                stringResource(R.string.block_compare_days_holiday),
                ScratchBlockKind.BOOLEAN,
                colors.operatorsFill,
                colors.operatorsBorder,
                RepeatCondition.CompareNumbers(
                    NumberExpr.DateMetric(DateMetricKind.DAYS_UNTIL_NEXT_STATUTORY_OFF),
                    CompareOp.LTE,
                    NumberExpr.Literal(2),
                ),
            ),
        )
        BlockPaletteCategory.VARIABLES -> variables
            .filter { it.type == VariableType.BOOLEAN }
            .map { v ->
                ScratchPaletteBlockSpec(
                    v.name,
                    ScratchBlockKind.BOOLEAN,
                    colors.variablesFill,
                    colors.variablesBorder,
                    RepeatCondition.VarBoolRead(v.name),
                )
            }
    }
    ScratchPaletteDrawer(
        categories = cats,
        selectedCategory = category,
        onSelectCategory = onCategorySelected,
        blocks = blocks,
        onPickBlock = onAddBlock,
        containerColor = if (isMiuix) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainer,
        textColor = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
        selectedBgColor = if (isMiuix) MiuixTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
