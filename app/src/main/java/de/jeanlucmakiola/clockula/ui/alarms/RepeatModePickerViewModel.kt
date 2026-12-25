package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateRepository
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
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

sealed interface RepeatModePickerUiState {
    data object Loading : RepeatModePickerUiState
    data object Gone : RepeatModePickerUiState

    data class Loaded(
        val alarmId: Long,
        val currentRule: RepeatRule,
        val holidayYears: Set<Int>,
        val lastSyncMillis: Long,
        val missingHolidayYears: List<Int>,
        val templates: List<RepeatTemplate>,
    ) : RepeatModePickerUiState
}

@HiltViewModel
class RepeatModePickerViewModel @Inject internal constructor(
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

    private val _state = MutableStateFlow<RepeatModePickerUiState>(RepeatModePickerUiState.Loading)
    val state: StateFlow<RepeatModePickerUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                alarms.alarm(alarmId),
                holidays.observeResolver(),
                templates.templates(),
            ) { alarm, resolver, templateList ->
                if (alarm == null) return@combine RepeatModePickerUiState.Gone
                val today = AlarmSchedule.today(wallClock.now(), zones.current())
                val missing = listOf(today.year, today.year + 1).filterNot(resolver::isYearCovered)
                RepeatModePickerUiState.Loaded(
                    alarmId = alarm.id,
                    currentRule = alarm.repeatRule,
                    holidayYears = resolver.coveredYears().sorted().toSet(),
                    lastSyncMillis = 0L,
                    missingHolidayYears = missing,
                    templates = templateList,
                )
            }.collect { _state.value = it }
        }
    }

    fun onSelectRule(rule: RepeatRule) {
        val repeating = rule.isRepeating
        appScope.launch {
            alarms.edit(alarmId) { alarm ->
                alarm.copy(
                    repeatRule = rule,
                    repeatDays = RepeatRule.legacyMask(rule),
                    skipNextOccurrence = alarm.skipNextOccurrence && repeating,
                    scheduledDate = alarm.scheduledDate.takeUnless { repeating },
                    pause = alarm.pause.takeIf { repeating },
                )
            }
            engine.onScheduleEdited(alarmId)
        }
    }

    /** 快照复制模板规则至当前闹钟，后续修改/删除模板不影响该闹钟。 */
    fun onApplyTemplate(template: RepeatTemplate) {
        onSelectRule(RepeatRule.Custom(template.root))
    }

    fun onRenameTemplate(template: RepeatTemplate, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        appScope.launch { templates.update(template.id, trimmed, template.root) }
    }

    fun onDeleteTemplate(id: Long) {
        appScope.launch { templates.delete(id) }
    }
}

