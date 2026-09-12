package de.jeanlucmakiola.clockula.ui.timers

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import kotlin.time.Duration

sealed interface TimerEditorUiState {
    data object Loading : TimerEditorUiState

    /** Deleted, here or elsewhere: there is nothing left to edit. */
    data object Gone : TimerEditorUiState

    data class Editing(
        val timerId: Long,
        val label: String,
        val duration: Duration,
        val mode: TimerMode,
        /** Only an IDLE timer's length may be edited (D3). */
        val canEditDuration: Boolean,
        val ringtone: TimerRingtoneSetting,
        val defaults: ClockDefaults,
    ) : TimerEditorUiState
}

data class TimerRingtoneSetting(
    val storedUri: String?,
    val effectiveUri: String?,
    val inherited: Boolean,
    val silent: Boolean,
    val title: String?,
    /** Reported, never rewritten (M5 D19). */
    val unavailable: Boolean,
    val accessMayLapse: Boolean,
)
