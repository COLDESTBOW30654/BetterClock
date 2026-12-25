package de.jeanlucmakiola.clockula.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.repeat.GlobalAlarmProgramCodec
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import de.jeanlucmakiola.clockula.domain.repeat.GlobalPresetId
import de.jeanlucmakiola.clockula.domain.repeat.GlobalStatement
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleValidator
import de.jeanlucmakiola.clockula.domain.repeat.RulePresetLibrary
import de.jeanlucmakiola.clockula.domain.repeat.RuleValidationIssue
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.ui.alarms.BlockEditorViewMode
import de.jeanlucmakiola.clockula.ui.alarms.BlockFeedback
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

enum class GlobalPaletteCategory {
    LOGIC,
    ACTIONS,
    ALARM_FILTER,
    HOLIDAY,
    CALENDAR,
    VARIABLES,
}

sealed interface GlobalAlarmRulesUiState {
    data object Loading : GlobalAlarmRulesUiState
    data class Loaded(
        val program: GlobalAlarmProgram,
        val today: LocalDate,
        val holidays: HolidayDayResolver,
        val alarms: List<Alarm>,
        val viewMode: BlockEditorViewMode,
        val paletteCategory: GlobalPaletteCategory,
        val errors: List<RuleValidationIssue>,
        val warnings: List<RuleValidationIssue>,
        val nodeCount: Int,
        val canUndo: Boolean,
        val canRedo: Boolean,
        val feedback: BlockFeedback?,
        /** 当前选中的规则索引（用于插入动作积木到 `thenActions` 或根部）。 */
        val selectedRuleIndex: Int?,
    ) : GlobalAlarmRulesUiState
}

/**
 * 「总闹钟高级自定义」纯 JVM 决策层：
 * 持久化至设备保护 `PrefStore`，修改后立即触发 `AlarmEngine.reschedule()`，
 * 并维护撤销/重做、变量声明、内置预设、JSON 导入/导出与沙盒所需只读快照。
 */
@HiltViewModel
class GlobalAlarmRulesViewModel @Inject internal constructor(
    private val settings: SettingsPrefs,
    private val alarms: AlarmRepository,
    private val holidays: HolidayRepository,
    private val engine: AlarmEngine,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    private val undoStack = ArrayDeque<GlobalAlarmProgram>()
    private val redoStack = ArrayDeque<GlobalAlarmProgram>()
    private val viewMode = MutableStateFlow(BlockEditorViewMode.BLOCKS)
    private val paletteCategory = MutableStateFlow(GlobalPaletteCategory.ACTIONS)
    private val selectedRuleIndex = MutableStateFlow<Int?>(null)
    private val feedback = MutableStateFlow<BlockFeedback?>(null)
    private val historyVersion = MutableStateFlow(0)

    private val _state = MutableStateFlow<GlobalAlarmRulesUiState>(GlobalAlarmRulesUiState.Loading)
    val state: StateFlow<GlobalAlarmRulesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                combine(settings.globalAlarmProgram, alarms.alarms(), holidays.observeResolver(), ::Triple),
                combine(viewMode, paletteCategory, selectedRuleIndex, feedback, historyVersion) { mode, cat, idx, fb, _ ->
                    Controls(mode, cat, idx, fb)
                },
            ) { (program, alarmList, resolver), controls ->
                val today = AlarmSchedule.today(wallClock.now(), zones.current())
                val validation = RepeatRuleValidator.validateProgram(program, today, resolver)
                val safeIdx = controls.selectedIdx?.takeIf {
                    it in program.statements.indices && program.statements[it] is GlobalStatement.IfThenElse
                }
                GlobalAlarmRulesUiState.Loaded(
                    program = program,
                    today = today,
                    holidays = resolver,
                    alarms = alarmList,
                    viewMode = controls.viewMode,
                    paletteCategory = controls.category,
                    errors = validation.errors,
                    warnings = validation.warnings,
                    nodeCount = RepeatRuleValidator.countProgramNodes(program),
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    feedback = controls.feedback,
                    selectedRuleIndex = safeIdx,
                )
            }.collect { _state.value = it }
        }
    }

    fun onToggleEnabled(enabled: Boolean) {
        val current = (_state.value as? GlobalAlarmRulesUiState.Loaded)?.program ?: return
        commit(current, current.copy(enabled = enabled))
    }

    fun onViewModeChanged(mode: BlockEditorViewMode) {
        viewMode.value = mode
    }

    fun onCategorySelected(category: GlobalPaletteCategory) {
        paletteCategory.value = category
    }

    fun onSelectRule(index: Int?) {
        selectedRuleIndex.value = index
    }

    fun onConsumeFeedback() {
        feedback.value = null
    }

    fun onAddStatement(statement: GlobalStatement) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        if (loaded.nodeCount >= RepeatRuleLimits.MAX_NODES) {
            feedback.value = BlockFeedback.MAX_NODES_REACHED
            return
        }
        val program = loaded.program
        val idx = loaded.selectedRuleIndex
        val nextStatements = if (idx != null && statement !is GlobalStatement.IfThenElse && idx in program.statements.indices) {
            val target = program.statements[idx] as? GlobalStatement.IfThenElse
            if (target != null) {
                program.statements.toMutableList().apply {
                    this[idx] = target.copy(thenActions = target.thenActions + statement)
                }
            } else {
                program.statements + statement
            }
        } else {
            program.statements + statement
        }
        val next = program.copy(statements = nextStatements)
        if (statement is GlobalStatement.IfThenElse && idx == null) {
            selectedRuleIndex.value = nextStatements.lastIndex
        }
        commit(program, next)
    }

    fun onAttachConditionToRule(ruleIndex: Int, condition: RepeatCondition) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val rule = loaded.program.statements.getOrNull(ruleIndex) as? GlobalStatement.IfThenElse ?: return
        val nextRule = rule.copy(condition = condition)
        val nextList = loaded.program.statements.toMutableList().apply { this[ruleIndex] = nextRule }
        commit(loaded.program, loaded.program.copy(statements = nextList))
    }

    fun onUpdateRule(ruleIndex: Int, updated: GlobalStatement.IfThenElse) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        if (ruleIndex !in loaded.program.statements.indices) return
        val nextList = loaded.program.statements.toMutableList().apply { this[ruleIndex] = updated }
        commit(loaded.program, loaded.program.copy(statements = nextList))
    }

    fun onDeleteStatement(index: Int) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        if (index !in loaded.program.statements.indices) return
        val nextList = loaded.program.statements.filterIndexed { i, _ -> i != index }
        if (loaded.selectedRuleIndex == index) selectedRuleIndex.value = null
        commit(loaded.program, loaded.program.copy(statements = nextList))
    }

    fun onDeleteActionInRule(ruleIndex: Int, actionIndex: Int) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val rule = loaded.program.statements.getOrNull(ruleIndex) as? GlobalStatement.IfThenElse ?: return
        val nextRule = rule.copy(thenActions = rule.thenActions.filterIndexed { i, _ -> i != actionIndex })
        val nextList = loaded.program.statements.toMutableList().apply { this[ruleIndex] = nextRule }
        commit(loaded.program, loaded.program.copy(statements = nextList))
    }

    fun onMoveStatement(index: Int, delta: Int) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val target = index + delta
        if (index !in loaded.program.statements.indices || target !in loaded.program.statements.indices) return
        val list = loaded.program.statements.toMutableList()
        val item = list.removeAt(index)
        list.add(target, item)
        commit(loaded.program, loaded.program.copy(statements = list))
    }

    fun onAddVariable(name: String, type: VariableType, initialBool: Boolean, initialNumber: Int) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty() || loaded.program.variables.any { it.name == trimmed }) {
            feedback.value = BlockFeedback.VAR_INVALID
            return
        }
        if (loaded.program.variables.size >= RepeatRuleLimits.MAX_VARIABLES) {
            feedback.value = BlockFeedback.VAR_LIMIT_REACHED
            return
        }
        val next = loaded.program.copy(
            variables = loaded.program.variables + AlarmVariableDecl(trimmed, type, initialBool, initialNumber),
        )
        commit(loaded.program, next)
    }

    fun onDeleteVariable(name: String) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        commit(loaded.program, loaded.program.copy(variables = loaded.program.variables.filterNot { it.name == name }))
    }

    fun onApplyPreset(presetId: GlobalPresetId, defaultRuleName: String) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val stmt = RulePresetLibrary.globalStatementPreset(presetId, defaultRuleName)
        val next = loaded.program.copy(enabled = true, statements = loaded.program.statements + stmt)
        selectedRuleIndex.value = next.statements.lastIndex
        commit(loaded.program, next)
        feedback.value = BlockFeedback.PRESET_APPLIED
    }

    fun onClearAll() {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        selectedRuleIndex.value = null
        commit(loaded.program, loaded.program.copy(statements = emptyList(), variables = emptyList()))
    }

    fun onUndo() {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(loaded.program)
        historyVersion.value += 1
        persist(prev)
    }

    fun onRedo() {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(loaded.program)
        historyVersion.value += 1
        persist(next)
    }

    fun exportJson(): String? {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return null
        return GlobalAlarmProgramCodec.exportGlobalProgram(loaded.program)
    }

    fun onImportJson(raw: String) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val imported = GlobalAlarmProgramCodec.importGlobalProgram(raw)
        if (imported == null) {
            feedback.value = BlockFeedback.IMPORT_FAILED
            return
        }
        selectedRuleIndex.value = null
        commit(loaded.program, imported)
        feedback.value = BlockFeedback.IMPORT_SUCCESS
    }

    fun onUpdateAction(ruleIndex: Int?, actionIndex: Int, action: GlobalAction) {
        val loaded = _state.value as? GlobalAlarmRulesUiState.Loaded ?: return
        val statements = loaded.program.statements.toMutableList()
        if (ruleIndex == null) {
            val old = statements.getOrNull(actionIndex) as? GlobalStatement.Action ?: return
            statements[actionIndex] = old.copy(effect = action)
        } else {
            val rule = statements.getOrNull(ruleIndex) as? GlobalStatement.IfThenElse ?: return
            val acts = rule.thenActions.toMutableList()
            val old = acts.getOrNull(actionIndex) as? GlobalStatement.Action ?: return
            acts[actionIndex] = old.copy(effect = action)
            statements[ruleIndex] = rule.copy(thenActions = acts)
        }
        commit(loaded.program, loaded.program.copy(statements = statements))
    }

    private fun commit(previous: GlobalAlarmProgram, next: GlobalAlarmProgram) {
        undoStack.addLast(previous)
        while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        redoStack.clear()
        historyVersion.value += 1
        persist(next)
    }

    private fun persist(program: GlobalAlarmProgram) {
        appScope.launch {
            settings.setGlobalAlarmProgram(program)
            engine.reschedule()
        }
    }

    private data class Controls(
        val viewMode: BlockEditorViewMode,
        val category: GlobalPaletteCategory,
        val selectedIdx: Int?,
        val feedback: BlockFeedback?,
    )

    private companion object {
        const val MAX_HISTORY = 20
    }
}
