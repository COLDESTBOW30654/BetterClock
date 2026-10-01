package de.jeanlucmakiola.clockula.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.DeviceStateReader
import de.jeanlucmakiola.clockula.domain.selfcheck.SelfCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The "why might my alarm not ring?" screen's state: a fresh [SelfCheck.evaluate]
 * read, repeated on [refresh] — called once on first composition and again on
 * every `ON_RESUME`, since the facts it reports (permissions, DND, volume) can
 * all change while the screen is in the background.
 */
@HiltViewModel
class SelfCheckViewModel @Inject internal constructor(
    private val deviceState: DeviceStateReader,
) : ViewModel() {

    private val _state = MutableStateFlow<SelfCheckUiState>(SelfCheckUiState.Loading)
    internal val state: StateFlow<SelfCheckUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val results = SelfCheck.evaluate(deviceState.read())
            _state.value = SelfCheckUiState.Loaded(results)
        }
    }
}
