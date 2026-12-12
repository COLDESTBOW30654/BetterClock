package de.jeanlucmakiola.clockula.ui.timers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** "Set timers with" (#31), for a duration dialog wherever it is opened from. */
@HiltViewModel
internal class TimerInputViewModel @Inject constructor(settings: SettingsPrefs) : ViewModel() {
    /** Null until read, so a dialog never shows the keypad for a frame before the fields. */
    val input: StateFlow<TimerInput?> = settings.timerInput
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
