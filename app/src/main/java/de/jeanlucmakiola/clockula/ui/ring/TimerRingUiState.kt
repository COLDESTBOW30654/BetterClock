package de.jeanlucmakiola.clockula.ui.ring

sealed interface TimerRingUiState {
    /** The timers have not been read yet. Every action is ignored. */
    data object Loading : TimerRingUiState

    data class Ringing(
        /** The timer the screen speaks for: the first expired one, in subject order. */
        val timerId: Long,
        /** Verbatim; blank stays blank — the screen supplies the fallback string. */
        val label: String,
        /** Expired timers besides [timerId]; each gets its own Stop once this one stops. */
        val otherExpired: Int,
    ) : TimerRingUiState

    /** Nothing has expired any more. The activity finishes. */
    data object Finished : TimerRingUiState
}
