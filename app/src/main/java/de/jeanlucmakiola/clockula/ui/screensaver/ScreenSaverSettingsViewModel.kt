package de.jeanlucmakiola.clockula.ui.screensaver

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverSettings
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The screen saver's two settings, for both places they are edited: Settings
 * → Clock, and the system's own screen saver settings ([ScreenSaverSettingsActivity]).
 * Every write lands at once, as everywhere else in Settings. Null until the
 * first read, so a row never shows a default it is about to change.
 */
@HiltViewModel
class ScreenSaverSettingsViewModel @Inject constructor(
    private val settings: SettingsPrefs,
) : ViewModel() {

    val state: StateFlow<ScreenSaverSettings?> = settings.screenSaver
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), null)

    fun onStyleSelected(style: ScreenSaverStyle) = viewModelScope.launch { settings.setScreenSaverStyle(style) }

    fun onNightModeChanged(enabled: Boolean) = viewModelScope.launch { settings.setScreenSaverNightMode(enabled) }

    private companion object {
        const val SUBSCRIPTION_GRACE_MS = 5_000L
    }
}
