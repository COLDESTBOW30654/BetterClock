package de.jeanlucmakiola.clockula.ui.alarms

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.alarm.PreviewOccurrence
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import java.time.LocalDate

data class OverrideValue<T>(val value: T, val inherited: Boolean)

internal object AlarmOverrides {
    /** `inherited == (stored == null)`. A stored `false` or `0` is a choice, not an absence. */
    fun <T> of(stored: T?, default: T): OverrideValue<T> =
        OverrideValue(value = stored ?: default, inherited = stored == null)
}

data class RingtoneSetting(
    /** The alarm's own override. null = inherit, `Ringtones.SILENT_URI` = silent. */
    val storedUri: String?,
    /** After `resolveSettings`. null means "let the device decide". */
    val effectiveUri: String?,
    val inherited: Boolean,
    val silent: Boolean,
    /** Resolved display title, or null when the device cannot name it. */
    val title: String?,
    /** [effectiveUri] cannot be opened for reading right now (M5 D19). */
    val unavailable: Boolean,
    /** A picked document's read grant could not be made persistent (M5 D20). */
    val accessMayLapse: Boolean,
)

sealed interface AlarmEditorUiState {
    data object Loading : AlarmEditorUiState

    /** The alarm is not there any more — deleted here or elsewhere. The screen pops. */
    data object Gone : AlarmEditorUiState

    data class Editing(
        val alarmId: Long,
        val time: TimeOfDay,
        val label: String,
        val repeatDays: RepeatDays,
        val repeatRule: RepeatRule,
        val upcomingPreview: List<PreviewOccurrence>,
        val missingHolidayYears: List<Int>,
        val noMatchWarning: Boolean,
        val skipNextOccurrence: Boolean,
        /** False for a one-shot alarm: skipping it would mean disabling it (M5 D14). */
        val canSkipNext: Boolean,
        /** A one-shot's date while it is still ahead. Only a one-shot can be scheduled. */
        val scheduledDate: LocalDate?,
        /** The first date the schedule picker offers: the date of the alarm's next occurrence. */
        val earliestScheduleDate: LocalDate,
        /** A repeating alarm's pause while any day of it is still to come. Only a repeating alarm can pause. */
        val pause: PauseRange?,
        /** The first date the pause picker offers. */
        val today: LocalDate,
        val ringtone: RingtoneSetting,
        val vibrate: OverrideValue<Boolean>,
        val snoozeMinutes: OverrideValue<Int>,
        val snoozeLimit: OverrideValue<Int>,
        val volumeRampSeconds: OverrideValue<Int>,
        val dismissChallenge: OverrideValue<DismissChallenge>,
        val useGlobalRules: Boolean = true,
        val disabledByGlobalRule: String? = null,
        /** So a picker can label "App default (10 minutes)". */
        val defaults: ClockDefaults,
    ) : AlarmEditorUiState
}

/** What a date picker may offer, as of the moment it opens. */
data class DatePickerBounds(val earliestScheduleDate: LocalDate, val today: LocalDate)
