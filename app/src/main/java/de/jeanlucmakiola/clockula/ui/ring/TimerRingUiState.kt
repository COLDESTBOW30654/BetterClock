package de.jeanlucmakiola.clockula.ui.ring

import kotlin.time.Duration

sealed interface TimerRingUiState {
    /** The timers have not been read yet. Every action is ignored. */
    data object Loading : TimerRingUiState

    data class Ringing(
        /** The timer the screen speaks for: the first expired one, in subject order. */
        val timerId: Long,
        /** Verbatim; blank stays blank — the screen supplies the fallback string. */
        val label: String,
        /** How long ago it finished, counted up on the screen (#41); null when unknown. */
        val overtime: Duration?,
        /** Expired timers besides [timerId]; each gets its own Stop once this one stops. */
        val otherExpired: Int,
    ) : TimerRingUiState

    /** Nothing has expired any more. The activity finishes. */
    data object Finished : TimerRingUiState
}
