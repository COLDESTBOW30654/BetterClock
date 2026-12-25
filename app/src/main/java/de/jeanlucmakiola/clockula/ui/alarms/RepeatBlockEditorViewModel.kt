package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.data.repeat.GlobalAlarmProgramCodec
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateRepository
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.alarm.RepeatRulePreview
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.HolidayMatcher
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatPresetId
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleValidator
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
import de.jeanlucmakiola.clockula.domain.repeat.RulePresetLibrary
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Scratch 3.0 积木规则编辑器的纯 JVM 决策层：维护撤销/重做栈、树路径增删改移动、
 * 变量表、内置预设模板库、JSON 导入/导出、校验预警与未来 3 次响铃预览。
 */
@HiltViewModel
class RepeatBlockEditorViewModel @Inject internal constructor(
    savedStateHandle: SavedStateHandle,
    private val alarms: AlarmRepository,
    private val holidays: HolidayRepository,
    private val templates: RepeatTemplateRepository,
    private val engine: AlarmEngine,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    val alarmId: Long = savedStateHandle.get<Long>(AlarmRoutes.ARG_ALARM_ID) ?: 0L

    private val undoStack = ArrayDeque<RepeatRule.Custom>()
    private val redoStack = ArrayDeque<RepeatRule.Custom>()

    private val selectedContainerPath = MutableStateFlow<List<Int>>(emptyList())
    private val viewMode = MutableStateFlow(BlockEditorViewMode.BLOCKS)
    private val paletteCategory = MutableStateFlow(BlockPaletteCategory.HOLIDAY)
    private val feedback = MutableStateFlow<BlockFeedback?>(null)
    private val historyVersion = MutableStateFlow(0)
    private val _state = MutableStateFlow<RepeatBlockEditorUiState>(RepeatBlockEditorUiState.Loading)
    val state: StateFlow<RepeatBlockEditorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                combine(
                    alarms.alarm(alarmId),
                    holidays.observeResolver(),
                    templates.templates(),
                ) { alarm, resolver, templateList -> Triple(alarm, resolver, templateList) },
                combine(
                    selectedContainerPath,
                    viewMode,
                    paletteCategory,
                    feedback,
                    historyVersion,
                ) { path, mode, category, fb, _ -> UiControls(path, mode, category, fb) },
            ) { (alarm, resolver, templateList), controls ->
                if (alarm == null) return@combine RepeatBlockEditorUiState.Gone
                val today = AlarmSchedule.today(wallClock.now(), zones.current())
                val custom = ensureCustom(alarm.repeatRule, today)
                val safePath = sanitizeContainerPath(custom.root, controls.path)
                val validation = RepeatRuleValidator.validate(custom, today, resolver)
                val preview = RepeatRulePreview.upcoming(
                    time = alarm.time,
                    rule = custom,
                    after = wallClock.now(),
                    zone = zones.current(),
                    holidays = resolver,
                    pause = AlarmSchedule.currentPause(alarm, wallClock.now(), zones.current()),
                    skipFirst = alarm.skipNextOccurrence,
                    count = 3,
                )
                RepeatBlockEditorUiState.Loaded(
                    alarmId = alarm.id,
                    time = alarm.time,
                    today = today,
                    root = custom.root,
                    variables = custom.variables,
                    holidayResolver = resolver,
                    selectedContainerPath = safePath,
                    viewMode = controls.viewMode,
                    paletteCategory = controls.category,
                    preview = preview,
                    errors = validation.errors,
                    warnings = validation.warnings,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    nodeCount = RepeatRuleValidator.countNodes(custom.root),
                    templates = templateList,
                    feedback = controls.feedback,
                )
            }.collect { _state.value = it }
        }
    }

    fun onViewModeChanged(mode: BlockEditorViewMode) {
        viewMode.value = mode
    }

    fun onPaletteCategorySelected(category: BlockPaletteCategory) {
        paletteCategory.value = category
    }

    fun onSelectContainer(path: List<Int>) {
        selectedContainerPath.value = path
    }

    fun onConsumeFeedback() {
        feedback.value = null
    }

    fun onAddVariable(name: String, type: VariableType, initialBool: Boolean = false, initialNumber: Int = 0) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty() || current.variables.any { it.name == trimmed }) {
            feedback.value = BlockFeedback.VAR_INVALID
            return
        }
        if (current.variables.size >= RepeatRuleLimits.MAX_VARIABLES) {
            feedback.value = BlockFeedback.VAR_LIMIT_REACHED
            return
        }
        val prev = RepeatRule.Custom(current.root, current.variables)
        val next = prev.copy(variables = current.variables + AlarmVariableDecl(trimmed, type, initialBool, initialNumber))
        commitCustom(prev, next)
    }

    fun onDeleteVariable(name: String) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val prev = RepeatRule.Custom(current.root, current.variables)
        val next = prev.copy(variables = current.variables.filterNot { it.name == name })
        if (next != prev) commitCustom(prev, next)
    }

    fun onAddBlock(block: RepeatCondition, targetContainerPath: List<Int>? = null) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val containerPath = sanitizeContainerPath(current.root, targetContainerPath ?: current.selectedContainerPath)
        val totalNodes = RepeatRuleValidator.countNodes(current.root) + RepeatRuleValidator.countNodes(block)
        if (totalNodes > RepeatRuleLimits.MAX_NODES) {
            feedback.value = BlockFeedback.MAX_NODES_REACHED
            return
        }
        val targetDepth = containerPath.size
        if (targetDepth + 1 + RepeatRuleValidator.maxDepth(block) > RepeatRuleLimits.MAX_DEPTH) {
            feedback.value = BlockFeedback.MAX_DEPTH_REACHED
            return
        }
        val updated = insertIntoContainer(current.root, containerPath, block)
        if (updated != current.root) {
            commitCustom(
                RepeatRule.Custom(current.root, current.variables),
                RepeatRule.Custom(updated, current.variables),
            )
        }
    }

    fun onUpdateNode(path: List<Int>, replacement: RepeatCondition) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val updated = replaceAtPath(current.root, path, replacement)
        if (updated != current.root) {
            commitCustom(
                RepeatRule.Custom(current.root, current.variables),
                RepeatRule.Custom(updated, current.variables),
            )
        }
    }

    fun onDeleteNode(path: List<Int>) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        if (path.isEmpty()) {
            val cleared = RepeatCondition.AllOf(emptyList())
            if (current.root != cleared) {
                commitCustom(
                    RepeatRule.Custom(current.root, current.variables),
                    RepeatRule.Custom(cleared, current.variables),
                )
            }
            return
        }
        val updated = removeAtPath(current.root, path)
        if (updated != current.root) {
            selectedContainerPath.value = emptyList()
            commitCustom(
                RepeatRule.Custom(current.root, current.variables),
                RepeatRule.Custom(updated, current.variables),
            )
        }
    }

    fun onMoveSibling(path: List<Int>, delta: Int) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        if (path.isEmpty()) return
        val updated = moveSiblingAtPath(current.root, path, delta)
        if (updated != current.root) {
            commitCustom(
                RepeatRule.Custom(current.root, current.variables),
                RepeatRule.Custom(updated, current.variables),
            )
        }
    }

    fun onMoveNodeIntoContainer(sourcePath: List<Int>, targetContainerPath: List<Int>) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        if (sourcePath.isEmpty()) return
        if (targetContainerPath.size >= sourcePath.size && targetContainerPath.take(sourcePath.size) == sourcePath) {
            return
        }
        val node = findAtPath(current.root, sourcePath) ?: return
        if (targetContainerPath.size + 1 + RepeatRuleValidator.maxDepth(node) > RepeatRuleLimits.MAX_DEPTH) {
            feedback.value = BlockFeedback.MAX_DEPTH_REACHED
            return
        }
        val removed = removeAtPath(current.root, sourcePath)
        val adjustedTarget = adjustPathAfterRemoval(targetContainerPath, sourcePath)
        val safeTarget = sanitizeContainerPath(removed, adjustedTarget)
        val updated = insertIntoContainer(removed, safeTarget, node)
        if (updated != current.root) {
            selectedContainerPath.value = safeTarget
            commitCustom(
                RepeatRule.Custom(current.root, current.variables),
                RepeatRule.Custom(updated, current.variables),
            )
        }
    }

    fun onClearAll() {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val empty = RepeatCondition.AllOf(emptyList())
        if (current.root != empty) {
            selectedContainerPath.value = emptyList()
            commitCustom(
                RepeatRule.Custom(current.root, current.variables),
                RepeatRule.Custom(empty, current.variables),
            )
        }
    }

    fun onUndo() {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(RepeatRule.Custom(current.root, current.variables))
        historyVersion.value += 1
        persistCustom(prev)
    }

    fun onRedo() {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(RepeatRule.Custom(current.root, current.variables))
        historyVersion.value += 1
        persistCustom(next)
    }

    fun onApplyPreset(presetId: RepeatPresetId) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val preset = RulePresetLibrary.conditionPreset(presetId)
        val nextRoot = if (isContainerNode(preset)) preset else RepeatCondition.AllOf(listOf(preset))
        selectedContainerPath.value = emptyList()
        commitCustom(
            RepeatRule.Custom(current.root, current.variables),
            RepeatRule.Custom(nextRoot, current.variables),
        )
        feedback.value = BlockFeedback.PRESET_APPLIED
    }

    fun exportRuleJson(): String? {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return null
        return GlobalAlarmProgramCodec.exportSingleRule(RepeatRule.Custom(current.root, current.variables))
    }

    fun onImportRuleJson(raw: String) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val imported = GlobalAlarmProgramCodec.importSingleRule(raw)
        if (imported == null) {
            feedback.value = BlockFeedback.IMPORT_FAILED
            return
        }
        selectedContainerPath.value = emptyList()
        commitCustom(RepeatRule.Custom(current.root, current.variables), imported)
        feedback.value = BlockFeedback.IMPORT_SUCCESS
    }

    fun onSaveAsTemplate(name: String) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        appScope.launch {
            templates.create(trimmed, current.root)
            feedback.value = BlockFeedback.TEMPLATE_SAVED
        }
    }

    fun onOverwriteTemplate(template: RepeatTemplate) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        appScope.launch {
            templates.update(template.id, template.name, current.root)
            feedback.value = BlockFeedback.TEMPLATE_UPDATED
        }
    }

    fun onDeleteTemplate(id: Long) {
        appScope.launch {
            templates.delete(id)
            feedback.value = BlockFeedback.TEMPLATE_DELETED
        }
    }

    fun onApplyTemplateSnapshot(template: RepeatTemplate) {
        val current = _state.value as? RepeatBlockEditorUiState.Loaded ?: return
        commitCustom(
            RepeatRule.Custom(current.root, current.variables),
            RepeatRule.Custom(template.root, current.variables),
        )
    }

    private fun commitCustom(previous: RepeatRule.Custom, next: RepeatRule.Custom) {
        undoStack.addLast(previous)
        while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        redoStack.clear()
        historyVersion.value += 1
        persistCustom(next)
    }

    private fun persistCustom(rule: RepeatRule.Custom) {
        appScope.launch {
            alarms.edit(alarmId) { alarm ->
                alarm.copy(
                    repeatRule = rule,
                    repeatDays = RepeatDays.NONE,
                    scheduledDate = null,
                )
            }
            engine.onScheduleEdited(alarmId)
        }
    }

    private fun ensureCustom(rule: RepeatRule, today: java.time.LocalDate): RepeatRule.Custom = when (rule) {
        is RepeatRule.Custom -> rule
        RepeatRule.SmartWorkday -> RepeatRule.Custom(
            RepeatCondition.AllOf(listOf(RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY))),
        )
        RepeatRule.SmartRestDay -> RepeatRule.Custom(
            RepeatCondition.AllOf(listOf(RepeatCondition.HolidayState(HolidayMatcher.SMART_REST_DAY))),
        )
        is RepeatRule.Weekly -> if (rule.days.isRepeating) {
            RepeatRule.Custom(RepeatCondition.AllOf(listOf(RepeatCondition.DaysOfWeek(rule.days))))
        } else {
            RepeatRule.Custom(RepeatCondition.AllOf(listOf(RepeatCondition.ExactDates(setOf(today)))))
        }
        RepeatRule.Once -> RepeatRule.Custom(RepeatCondition.AllOf(emptyList()))
    }

    private data class UiControls(
        val path: List<Int>,
        val viewMode: BlockEditorViewMode,
        val category: BlockPaletteCategory,
        val feedback: BlockFeedback?,
    )

    companion object {
        private const val MAX_HISTORY = 20

        fun isContainerNode(node: RepeatCondition): Boolean = when (node) {
            is RepeatCondition.AllOf,
            is RepeatCondition.AnyOf,
            is RepeatCondition.Xor,
            is RepeatCondition.AtLeastN,
            is RepeatCondition.Not,
            is RepeatCondition.DateOffset,
            is RepeatCondition.IfThenElse,
            -> true
            else -> false
        }

        fun findAtPath(root: RepeatCondition, path: List<Int>): RepeatCondition? {
            if (path.isEmpty()) return root
            val idx = path.first()
            val rest = path.drop(1)
            return when (root) {
                is RepeatCondition.AllOf -> root.children.getOrNull(idx)?.let { findAtPath(it, rest) }
                is RepeatCondition.AnyOf -> root.children.getOrNull(idx)?.let { findAtPath(it, rest) }
                is RepeatCondition.Xor -> root.children.getOrNull(idx)?.let { findAtPath(it, rest) }
                is RepeatCondition.AtLeastN -> root.children.getOrNull(idx)?.let { findAtPath(it, rest) }
                is RepeatCondition.Not -> if (idx == 0) findAtPath(root.child, rest) else null
                is RepeatCondition.DateOffset -> if (idx == 0) findAtPath(root.condition, rest) else null
                is RepeatCondition.IfThenElse -> when (idx) {
                    0 -> findAtPath(root.condition, rest)
                    1 -> findAtPath(root.thenBranch, rest)
                    2 -> findAtPath(root.elseBranch, rest)
                    else -> null
                }
                else -> null
            }
        }

        private fun sanitizeContainerPath(root: RepeatCondition, path: List<Int>): List<Int> {
            val target = findAtPath(root, path)
            return if (target != null && isContainerNode(target)) path else emptyList()
        }

        private fun insertIntoContainer(
            node: RepeatCondition,
            path: List<Int>,
            block: RepeatCondition,
        ): RepeatCondition {
            if (path.isEmpty()) {
                return when (node) {
                    is RepeatCondition.AllOf -> node.copy(children = node.children + block)
                    is RepeatCondition.AnyOf -> node.copy(children = node.children + block)
                    is RepeatCondition.Xor -> node.copy(children = node.children + block)
                    is RepeatCondition.AtLeastN -> node.copy(children = node.children + block)
                    is RepeatCondition.Not -> node.copy(child = block)
                    is RepeatCondition.DateOffset -> node.copy(condition = block)
                    is RepeatCondition.IfThenElse -> node.copy(thenBranch = block)
                    else -> RepeatCondition.AllOf(listOf(node, block))
                }
            }
            val idx = path.first()
            val rest = path.drop(1)
            return when (node) {
                is RepeatCondition.AllOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) insertIntoContainer(c, rest, block) else c },
                )
                is RepeatCondition.AnyOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) insertIntoContainer(c, rest, block) else c },
                )
                is RepeatCondition.Xor -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) insertIntoContainer(c, rest, block) else c },
                )
                is RepeatCondition.AtLeastN -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) insertIntoContainer(c, rest, block) else c },
                )
                is RepeatCondition.Not -> if (idx == 0) node.copy(child = insertIntoContainer(node.child, rest, block)) else node
                is RepeatCondition.DateOffset -> if (idx == 0) node.copy(condition = insertIntoContainer(node.condition, rest, block)) else node
                is RepeatCondition.IfThenElse -> when (idx) {
                    0 -> node.copy(condition = insertIntoContainer(node.condition, rest, block))
                    1 -> node.copy(thenBranch = insertIntoContainer(node.thenBranch, rest, block))
                    2 -> node.copy(elseBranch = insertIntoContainer(node.elseBranch, rest, block))
                    else -> node
                }
                else -> node
            }
        }

        private fun replaceAtPath(
            node: RepeatCondition,
            path: List<Int>,
            replacement: RepeatCondition,
        ): RepeatCondition {
            if (path.isEmpty()) return replacement
            val idx = path.first()
            val rest = path.drop(1)
            return when (node) {
                is RepeatCondition.AllOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) replaceAtPath(c, rest, replacement) else c },
                )
                is RepeatCondition.AnyOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) replaceAtPath(c, rest, replacement) else c },
                )
                is RepeatCondition.Xor -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) replaceAtPath(c, rest, replacement) else c },
                )
                is RepeatCondition.AtLeastN -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) replaceAtPath(c, rest, replacement) else c },
                )
                is RepeatCondition.Not -> if (idx == 0) node.copy(child = replaceAtPath(node.child, rest, replacement)) else node
                is RepeatCondition.DateOffset -> if (idx == 0) node.copy(condition = replaceAtPath(node.condition, rest, replacement)) else node
                is RepeatCondition.IfThenElse -> when (idx) {
                    0 -> node.copy(condition = replaceAtPath(node.condition, rest, replacement))
                    1 -> node.copy(thenBranch = replaceAtPath(node.thenBranch, rest, replacement))
                    2 -> node.copy(elseBranch = replaceAtPath(node.elseBranch, rest, replacement))
                    else -> node
                }
                else -> node
            }
        }

        private fun removeAtPath(node: RepeatCondition, path: List<Int>): RepeatCondition {
            if (path.size == 1) {
                val idx = path.first()
                return when (node) {
                    is RepeatCondition.AllOf -> node.copy(children = node.children.filterIndexed { i, _ -> i != idx })
                    is RepeatCondition.AnyOf -> node.copy(children = node.children.filterIndexed { i, _ -> i != idx })
                    is RepeatCondition.Xor -> node.copy(children = node.children.filterIndexed { i, _ -> i != idx })
                    is RepeatCondition.AtLeastN -> node.copy(children = node.children.filterIndexed { i, _ -> i != idx })
                    is RepeatCondition.Not -> if (idx == 0) node.copy(child = RepeatCondition.AllOf(emptyList())) else node
                    is RepeatCondition.DateOffset -> if (idx == 0) node.copy(condition = RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY)) else node
                    else -> node
                }
            }
            val idx = path.first()
            val rest = path.drop(1)
            return when (node) {
                is RepeatCondition.AllOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) removeAtPath(c, rest) else c },
                )
                is RepeatCondition.AnyOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) removeAtPath(c, rest) else c },
                )
                is RepeatCondition.Xor -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) removeAtPath(c, rest) else c },
                )
                is RepeatCondition.AtLeastN -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) removeAtPath(c, rest) else c },
                )
                is RepeatCondition.Not -> if (idx == 0) node.copy(child = removeAtPath(node.child, rest)) else node
                is RepeatCondition.DateOffset -> if (idx == 0) node.copy(condition = removeAtPath(node.condition, rest)) else node
                is RepeatCondition.IfThenElse -> when (idx) {
                    0 -> node.copy(condition = removeAtPath(node.condition, rest))
                    1 -> node.copy(thenBranch = removeAtPath(node.thenBranch, rest))
                    2 -> node.copy(elseBranch = removeAtPath(node.elseBranch, rest))
                    else -> node
                }
                else -> node
            }
        }

        private fun moveSiblingAtPath(node: RepeatCondition, path: List<Int>, delta: Int): RepeatCondition {
            if (path.size == 1) {
                val idx = path.first()
                val target = idx + delta
                fun reorder(list: List<RepeatCondition>): List<RepeatCondition> {
                    if (target !in list.indices) return list
                    val copy = list.toMutableList()
                    val item = copy.removeAt(idx)
                    copy.add(target, item)
                    return copy
                }
                return when (node) {
                    is RepeatCondition.AllOf -> node.copy(children = reorder(node.children))
                    is RepeatCondition.AnyOf -> node.copy(children = reorder(node.children))
                    is RepeatCondition.Xor -> node.copy(children = reorder(node.children))
                    is RepeatCondition.AtLeastN -> node.copy(children = reorder(node.children))
                    else -> node
                }
            }
            val idx = path.first()
            val rest = path.drop(1)
            return when (node) {
                is RepeatCondition.AllOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) moveSiblingAtPath(c, rest, delta) else c },
                )
                is RepeatCondition.AnyOf -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) moveSiblingAtPath(c, rest, delta) else c },
                )
                is RepeatCondition.Xor -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) moveSiblingAtPath(c, rest, delta) else c },
                )
                is RepeatCondition.AtLeastN -> node.copy(
                    children = node.children.mapIndexed { i, c -> if (i == idx) moveSiblingAtPath(c, rest, delta) else c },
                )
                is RepeatCondition.Not -> if (idx == 0) node.copy(child = moveSiblingAtPath(node.child, rest, delta)) else node
                is RepeatCondition.DateOffset -> if (idx == 0) node.copy(condition = moveSiblingAtPath(node.condition, rest, delta)) else node
                else -> node
            }
        }

        private fun adjustPathAfterRemoval(target: List<Int>, removed: List<Int>): List<Int> {
            if (removed.isEmpty() || target.size < removed.size) return target
            val parentLen = removed.size - 1
            if (target.take(parentLen) != removed.take(parentLen)) return target
            val remIdx = removed[parentLen]
            val tgtIdx = target[parentLen]
            if (tgtIdx <= remIdx) return target
            return target.toMutableList().apply { this[parentLen] = tgtIdx - 1 }
        }
    }
}
