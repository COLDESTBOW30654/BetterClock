package de.jeanlucmakiola.clockula.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.live.LivePillMode
import de.jeanlucmakiola.clockula.domain.live.LivePillState
import de.jeanlucmakiola.clockula.domain.live.LivePillSubject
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
) : ViewModel() {

    val livePill: StateFlow<LivePillState?> = source.state()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Pause a running subject, resume a paused one. No-op when [LivePillState.canPause] is false. */
    fun onPillPrimaryAction(state: LivePillState) {
        if (!state.canPause) return
        val resume = state.mode == LivePillMode.PAUSED
        viewModelScope.launch {
            when (val subject = state.subject) {
                is LivePillSubject.TimerSubject ->
                    if (resume) timers.start(subject.timerId) else timers.pause(subject.timerId)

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
                // timer the user configured and will want again.
                is LivePillSubject.TimerSubject -> timers.reset(subject.timerId)
                LivePillSubject.StopwatchSubject -> stopwatch.reset()
            }
        }
    }

    private companion object {
        /** Long enough to survive a rotation without re-subscribing the repositories. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
