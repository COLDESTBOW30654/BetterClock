package de.jeanlucmakiola.clockula.ui.ring

import de.jeanlucmakiola.clockula.domain.TimeOfDay

sealed interface RingUiState {
    /** The session has not been read from storage yet. Every action is ignored. */
    data object Loading : RingUiState

    data class Ringing(
        val time: TimeOfDay,
        /** Verbatim; blank stays blank — the screen supplies the fallback string. */
        val label: String,
        val canSnooze: Boolean,
        val challenge: ChallengeUiState,
    ) : RingUiState

    /** Nothing is ringing any more. The activity finishes. */
    data object Finished : RingUiState
}

sealed interface ChallengeUiState {
    /** No challenge: Dismiss is one tap. */
    data object Direct : ChallengeUiState

    data class Math(
        val prompt: String,
        val typed: String,
        val wrongAttempts: Int,
        val showedWrong: Boolean,
        val escapeAvailable: Boolean,
    ) : ChallengeUiState

    data class Hold(
        val progress: Float,
        val escapeAvailable: Boolean,
    ) : ChallengeUiState
}
