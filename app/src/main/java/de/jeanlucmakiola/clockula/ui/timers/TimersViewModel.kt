package de.jeanlucmakiola.clockula.ui.timers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.ui.common.UndoSlot
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import javax.inject.Inject

/**
 * The Timers tab: what it shows, the setup panel's one Start, and the six
 * lifecycle verbs — every one of which goes through [TimerEngine], because each
 * can move the expiry slot or the service (D2).
 */
@HiltViewModel
class TimersViewModel @Inject internal constructor(
    private val timers: TimerRepository,
    private val engine: TimerEngine,
    private val settings: SettingsPrefs,
    source: TimerListSource,
    elapsed: ElapsedRealtimeClock,
    // `@param:` — the qualifier has no explicit @Target, and K2 resolves a bare
    // annotation on a constructor `val` to the property instead.
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    /** `WhileSubscribed(5_000)`, seeded [TimersUiState.Loading]. */
    val state: StateFlow<TimersUiState> =
        combine(source.rows(), settings.timerPresets) { rows, presets ->
            TimersUiState.Loaded(rows, presets)
        }
            // `WhileSubscribed`, not `Eagerly`: the upstream is a one-second
            // ticker over every timer, and eager sharing would keep it running
            // with nobody looking — the editor on top, or the app in the
            // background. The timeout is what gives rotation the same resilience
            // eager sharing did (M5's lesson).
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), TimersUiState.Loading)

    /**
     * True from the tap until the timer exists. A double-tapped Start would
     * otherwise create **two** timers, and the second would be litter the user
     * has to find and delete (M5's other lesson, D23).
     */
    private var creating: Boolean = false

    /** Creates a timer of [duration] and starts it. Re-entrant taps create one timer (D23). */
    fun onStartNew(duration: Duration) {
        if (creating) return
        // Outside `TimerPresets.MIN..MAX` there is nothing honest to create: the
        // panel's Start is disabled there, so this is the stale-caller guard.
        if (duration !in TimerPresets.MIN..TimerPresets.MAX) return
        creating = true
        viewModelScope.launch {
            try {
                val id = timers.create(TimerDraft(duration = duration))
                // "Start" is the commit point, so the row is running the moment
                // it exists — which is what pressing Start asked for (D23).
                engine.start(id)
            } finally {
                creating = false
            }
        }
    }

    fun onStart(timerId: Long) = launchOnEngine { engine.start(timerId) }

    fun onPause(timerId: Long) = launchOnEngine { engine.pause(timerId) }

    fun onReset(timerId: Long) = launchOnEngine { engine.reset(timerId) }

    fun onAddMinute(timerId: Long) = launchOnEngine { engine.addTime(timerId) }

    fun onSubtractMinute(timerId: Long) = launchOnEngine { engine.addTime(timerId, -1.minutes) }

    private val undo = UndoSlot<Timer>(elapsed)

    /**
     * The deleted timer the snackbar offers to bring back. Null when none. Held
     * here, not in the screen, so a rotation re-shows the snackbar rather than
     * losing the Undo; a newer delete replaces it.
     */
    val pendingUndo: StateFlow<Timer?> = undo.pending

    /**
     * Through the engine, so a *ringing* timer cannot be deleted into a stuck
     * ring (D2). Still no confirmation; the snackbar's Undo now covers the slip.
     */
    fun onDelete(timerId: Long) {
        // On the application scope, as the alarm list's is: a back press while
        // the engine lock is busy must not drop a delete the user saw happen.
        appScope.launch { engine.delete(timerId)?.let(undo::offer) }
    }

    /**
     * The snackbar's Undo. Claimed first, so a double tap restores once, and
     * restored on the application scope: once claimed there is no second
     * chance, so a back press that clears this ViewModel must not drop it.
     */
    fun onUndoDelete(timer: Timer) {
        if (!undo.take(timer)) return
        appScope.launch { engine.restore(timer) }
    }

    /** The snackbar timed out or was swiped away: the delete stands. */
    fun onUndoExpired(timer: Timer) {
        undo.take(timer)
    }

    /** Offered too long ago to show a snackbar for now ([UndoSlot.isStale]). */
    fun isUndoStale(timer: Timer): Boolean = undo.isStale(timer)

    /** The snackbar is up; only its answer settles the deletion now. */
    fun onUndoShown(timer: Timer) = undo.markShown(timer)

    fun onSavePreset(duration: Duration) {
        viewModelScope.launch { settings.addTimerPreset(duration) }
    }

    fun onRemovePreset(duration: Duration) {
        viewModelScope.launch { settings.removeTimerPreset(duration) }
    }

    private fun launchOnEngine(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        /** The window a rotation has to re-subscribe in before the ticker is dropped. */
        const val SUBSCRIPTION_GRACE_MS = 5_000L
    }
}
