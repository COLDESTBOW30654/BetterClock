package de.jeanlucmakiola.clockula.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.live.LivePillMode
import de.jeanlucmakiola.clockula.domain.live.LivePillState
import de.jeanlucmakiola.clockula.domain.live.LivePillSubject
import de.jeanlucmakiola.clockula.timer.TimerEngine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The pill's state and its two actions, shared by every tab. */
@HiltViewModel
class ShellViewModel @Inject internal constructor(
    source: LivePillSource,
    private val timers: TimerRepository,
    private val stopwatch: StopwatchRepository,
    // M6 D25: the pill's timer branch goes through the engine, so pausing from
    // the pill moves the expiry slot and the service with it.
    private val timerEngine: TimerEngine,
) : ViewModel() {

    val livePill: StateFlow<LivePillState?> = source.state()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Pause a running subject, resume a paused one. No-op when [LivePillState.canPause] is false. */
    fun onPillPrimaryAction(state: LivePillState) {
        if (!state.canPause) return
        val resume = state.mode == LivePillMode.PAUSED
        viewModelScope.launch {
            when (val subject = state.subject) {
                // Through the engine, not the repository: without it, pausing
                // from the pill would leave the expiry slot pointing at a dead
                // deadline and the service posting a stale notification (D25).
                is LivePillSubject.TimerSubject ->
                    if (resume) timerEngine.start(subject.timerId) else timerEngine.pause(subject.timerId)

                LivePillSubject.StopwatchSubject ->
                    if (resume) stopwatch.start() else stopwatch.pause()
            }
        }
    }

    /** Stop: `reset()`, never `delete()`. */
    fun onPillStop(state: LivePillState) {
        viewModelScope.launch {
            when (val subject = state.subject) {
                // Reset, not delete: the pill must not be able to destroy a
                // timer the user configured and will want again — and it is what
                // makes a timer its own preset (D13). Through the engine, so
                // stopping a *sounding* timer closes the ring session with it.
                is LivePillSubject.TimerSubject -> timerEngine.reset(subject.timerId)
                LivePillSubject.StopwatchSubject -> stopwatch.reset()
            }
        }
    }

    private companion object {
        /** Long enough to survive a rotation without re-subscribing the repositories. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
