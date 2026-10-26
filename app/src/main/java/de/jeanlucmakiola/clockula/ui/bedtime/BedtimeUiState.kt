package de.jeanlucmakiola.clockula.ui.bedtime

import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings

/** The bedtime screen's state (issue #1). */
internal sealed interface BedtimeUiState {
    data object Loading : BedtimeUiState

    data class Loaded(
        val settings: BedtimeSettings,
        /** Whether the user granted Do Not Disturb access; without it only the reminder works. */
        val hasAccess: Boolean,
        /** Android 15 and later: the mode can carry screen effects. */
        val supportsEffects: Boolean,
        /** The system rule's id while it exists, for the "open in Settings" link. */
        val ruleId: String?,
    ) : BedtimeUiState
}
