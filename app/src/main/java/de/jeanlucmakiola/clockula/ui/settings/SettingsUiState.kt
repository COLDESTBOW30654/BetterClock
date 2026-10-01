package de.jeanlucmakiola.clockula.ui.settings

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.floret.prefs.Appearance

/** The settings hub's state: the appearance choices and the clock defaults. */
internal sealed interface SettingsUiState {
    data object Loading : SettingsUiState
    data class Loaded(val appearance: Appearance, val defaults: ClockDefaults) : SettingsUiState
}

/** Which of the two default ringtones the picker is editing. */
internal enum class DefaultRingtoneKind { ALARM, TIMER }
