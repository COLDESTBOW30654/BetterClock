package de.jeanlucmakiola.clockula.ui.stopwatch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The tab's state and its four verbs; every verb goes through the engine (D2). */
@HiltViewModel
class StopwatchViewModel @Inject internal constructor(
    private val engine: StopwatchEngine,
    private val source: StopwatchSource,
) : ViewModel() {

    /** `WhileSubscribed(5_000)`, seeded [StopwatchUiState.Loading]. */
    val state: StateFlow<StopwatchUiState> = source.state()
        // `WhileSubscribed`, not `Eagerly`: the upstream is a 60 Hz ticker, and
        // eager sharing would keep it running with nobody looking. The timeout
        // is what gives rotation its resilience, exactly as the Timers tab.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), StopwatchUiState.Loading)

    /** Start from idle, Resume from paused — one control, because the engine knows which (D13). */
    fun onStart() = launchOnEngine { engine.start() }

    fun onPause() = launchOnEngine { engine.pause() }

    fun onLap() = launchOnEngine { engine.lap() }

    fun onReset() = launchOnEngine { engine.reset() }

    private fun launchOnEngine(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        /** The window a rotation has to re-subscribe in before the ticker is dropped. */
        const val SUBSCRIPTION_GRACE_MS = 5_000L
    }
}
