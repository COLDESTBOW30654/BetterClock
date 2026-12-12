package de.jeanlucmakiola.clockula.ui.settings

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.floret.prefs.Appearance

/**
 * The settings hub's state: the appearance choices, the clock defaults, and
 * the self-check's problem count — null until that one-off read completes, so
 * the row shows nothing rather than a wrong zero while it's in flight.
 */
internal sealed interface SettingsUiState {
    data object Loading : SettingsUiState
    data class Loaded(
        val appearance: Appearance,
        val defaults: ClockDefaults,
        val selfCheckProblemCount: Int? = null,
        /** The world clock's "Display time with seconds" (#23); not a clock default. */
        val worldClockSeconds: Boolean,
        /** The world clock's "Compact home clock" (#29); not a clock default either. */
        val compactHomeClock: Boolean,
        /** The stored choice; the screen pairs it with the overlay permission. */
        val ringOverOtherApps: Boolean,
        /** "Week starts on" (#30); not a clock default either. */
        val weekStart: WeekStartPref,
        /** How a timer's length is typed (#31); not a clock default either. */
        val timerInput: TimerInput = TimerInput.KEYPAD,
    ) : SettingsUiState
}

/** Which of the two default ringtones the picker is editing. */
internal enum class DefaultRingtoneKind { ALARM, TIMER }
