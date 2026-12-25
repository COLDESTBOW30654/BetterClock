package de.jeanlucmakiola.clockula.ui.alarms

import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.alarm.PreviewOccurrence
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
import de.jeanlucmakiola.clockula.domain.repeat.RuleValidationIssue
import java.time.LocalDate

enum class BlockEditorViewMode {
    BLOCKS,
    CANVAS_2D,
    EXPRESSION,
}

enum class BlockPaletteCategory {
    LOGIC,
    WEEKDAY,
    HOLIDAY,
    CALENDAR,
    LUNAR,
    OPERATORS,
    VARIABLES,
}

enum class BlockFeedback {
    MAX_DEPTH_REACHED,
    MAX_NODES_REACHED,
    TEMPLATE_SAVED,
    TEMPLATE_UPDATED,
    TEMPLATE_DELETED,
    PRESET_APPLIED,
    IMPORT_SUCCESS,
    IMPORT_FAILED,
    VAR_LIMIT_REACHED,
    VAR_INVALID,
}

sealed interface RepeatBlockEditorUiState {
    data object Loading : RepeatBlockEditorUiState
    data object Gone : RepeatBlockEditorUiState

    data class Loaded(
        val alarmId: Long,
        val time: TimeOfDay,
        val today: LocalDate,
        val root: RepeatCondition,
        val variables: List<AlarmVariableDecl>,
        val holidayResolver: HolidayDayResolver,
        /** 当前选中的插入目标路径（空列表表示根；Not/DateOffset 子项索引为 0；IfThenElse 依次为 0=条件/1=真分支/2=假分支）。 */
        val selectedContainerPath: List<Int>,
        val viewMode: BlockEditorViewMode,
        val paletteCategory: BlockPaletteCategory,
        val preview: List<PreviewOccurrence>,
        val errors: List<RuleValidationIssue>,
        val warnings: List<RuleValidationIssue>,
        val canUndo: Boolean,
        val canRedo: Boolean,
        val nodeCount: Int,
        val templates: List<RepeatTemplate>,
        val feedback: BlockFeedback?,
    ) : RepeatBlockEditorUiState
}
