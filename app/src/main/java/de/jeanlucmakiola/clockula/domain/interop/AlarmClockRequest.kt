package de.jeanlucmakiola.clockula.domain.interop

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import kotlin.time.Duration

enum class InteropSurface { ALARMS, TIMERS }

/** The sanitised SET_ALARM fields. A null [time] means the caller did not (validly) give one. */
data class AlarmSpec(
    val time: TimeOfDay?,
    val repeatDays: RepeatDays,
    val label: String,
    val ringtoneUri: String?,
    /** Null = inherit `ClockDefaults`; an explicit false is a choice. */
    val vibrate: Boolean?,
) {
    val isComplete: Boolean get() = time != null
}

sealed interface AlarmSearch {
    data class ById(val alarmId: Long) : AlarmSearch
    data object Next : AlarmSearch
    data object All : AlarmSearch

    /** Minutes of day. [alsoMinutesOfDay] carries the AM/PM twin when IS_PM was absent. */
    data class AtTime(val minutesOfDay: Int, val alsoMinutesOfDay: Int?) : AlarmSearch
    data class ByLabel(val phrase: String) : AlarmSearch

    /** No URI and no search mode. */
    data object Unspecified : AlarmSearch

    /**
     * A search mode was given but its parameters are unusable, **or** a data
     * URI was given that names no alarm. "Absent" and "present but unusable"
     * are not the same question: widening a caller's mistyped deeplink to
     * "every enabled alarm" dismisses alarms nobody named.
     */
    data object Unusable : AlarmSearch
}

/** Which timer `DISMISS_TIMER` names. The URI's three states, kept apart. */
sealed interface TimerSearch {
    data class ById(val timerId: Long) : TimerSearch

    /** No data URI at all: the contract's "dismiss the expired timers". */
    data object AllExpired : TimerSearch

    /** A data URI was given and it names no timer of ours: nothing is dismissed. */
    data object Unusable : TimerSearch
}

sealed interface AlarmClockRequest {
    /** [skipUi] is already false when [spec] is incomplete — the contract ignores it there. */
    data class SetAlarm(val spec: AlarmSpec, val skipUi: Boolean) : AlarmClockRequest
    data class SetTimer(val length: Duration?, val label: String, val skipUi: Boolean) : AlarmClockRequest
    data class Show(val surface: InteropSurface) : AlarmClockRequest
    data class DismissAlarm(val search: AlarmSearch) : AlarmClockRequest

    /** Null [minutes] = use the alarm's own resolved snooze length. Already clamped. */
    data class SnoozeAlarm(val minutes: Int?) : AlarmClockRequest

    data class DismissTimer(val search: TimerSearch) : AlarmClockRequest
    data object Unsupported : AlarmClockRequest
}

sealed interface InteropOutcome {
    /** Finish the door; show nothing. */
    data object Done : InteropOutcome
    data class Show(val surface: InteropSurface) : InteropOutcome
    data class OpenAlarmEditor(val alarmId: Long) : InteropOutcome

    /** The Timers tab with the setup panel open. */
    data object ComposeTimer : InteropOutcome
    data class ChooseAlarmToDismiss(val alarmIds: List<Long>) : InteropOutcome
}
