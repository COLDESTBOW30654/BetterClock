package de.jeanlucmakiola.clockula.ui.ring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRingStateStore
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.timer.TimerReadings
import de.jeanlucmakiola.clockula.timer.TimerEngine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import javax.inject.Inject

/**
 * The timer ring screen's behaviour: which expired timer it speaks for, and the
 * same two verbs as the notification's buttons, through the engine — so the
 * screen, the shade and the Timers tab can never disagree about what Stop does.
 */
@HiltViewModel
class TimerRingViewModel @Inject constructor(
    timers: TimerRepository,
    ringState: TimerRingStateStore,
    settings: SettingsPrefs,
    private val engine: TimerEngine,
    elapsed: ElapsedRealtimeClock,
    wall: WallClock,
    ticker: Ticker,
) : ViewModel() {

    /**
     * Re-read on a tick as well as on every write: a row stored RUNNING *reads*
     * EXPIRED once its time is up, before the engine's sweep has written it, and
     * the auto-silence window ends without anything being written at all.
     */
    val state: StateFlow<TimerRingUiState> =
        combine(
            timers.timers(),
            ringState.soundingSince,
            settings.defaults.map { it.timerSilenceAfter }.distinctUntilChanged(),
            ticker.ticks(TICK),
        ) { rows, soundingSince, silenceAfter, _ ->
            val now = wall.now()
            val elapsedNow = elapsed.elapsedRealtime()
            val expired = TimerReadings.expired(TimerReadings.active(rows, elapsedNow, now))
            val subject = expired.firstOrNull()
            // Auto-silence leaves the rows EXPIRED (D11) but ends the ring, and a
            // screen held on over a silent timer is only a battery drain.
            val silenced = soundingSince != null && now - soundingSince >= silenceAfter
            if (subject == null || silenced) {
                TimerRingUiState.Finished
            } else {
                TimerRingUiState.Ringing(
                    timerId = subject.timer.id,
                    label = subject.timer.label,
                    // Whole seconds, so the state changes once a tick and not on every read.
                    overtime = TimerReadings.overtime(subject, elapsedNow, now)
                        ?.inWholeSeconds?.seconds,
                    otherExpired = expired.size - 1,
                )
            }
        }
            .distinctUntilChanged()
            // Stops a while after the screen goes to the background, so a ring
            // screen left behind Home does not tick forever; the grace period
            // covers a rotation without flashing back to Loading.
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TimerRingUiState.Loading)

    /**
     * "Stop": the notification's RESET on an expired timer. The guarded verb,
     * because the id may be one emission old: a "+1 min" from here or the shade
     * can have set the timer running again, and that countdown must survive.
     */
    fun onStop() {
        val ringing = state.value as? TimerRingUiState.Ringing ?: return
        viewModelScope.launch { engine.dismissExpired(ringing.timerId) }
    }

    fun onAddMinute() {
        val ringing = state.value as? TimerRingUiState.Ringing ?: return
        viewModelScope.launch { engine.addTime(ringing.timerId) }
    }

    private companion object {
        val TICK = 1.seconds
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
