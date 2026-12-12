package de.jeanlucmakiola.clockula.ui.timers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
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
        combine(source.rows(), settings.timerPresets, settings.timerInput) { rows, presets, input ->
            TimersUiState.Loaded(rows, presets, input)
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

    /**
     * The card's Stop: a reset with an Undo (#36), since Stop is now one tap
     * away on a running timer. On the application scope, as a delete is.
     */
    fun onStop(timerId: Long) {
        appScope.launch { engine.stop(timerId)?.let { undo.offer(TimerUndo(it, stopped = true)) } }
    }

    fun onAddMinute(timerId: Long) = launchOnEngine { engine.addTime(timerId) }

    fun onSubtractMinute(timerId: Long) = launchOnEngine { engine.addTime(timerId, -1.minutes) }

    private val undo = UndoSlot<TimerUndo>(elapsed)

    /**
     * The deleted or stopped timer the chip offers to bring back. Null when
     * none. Held here, not in the screen, so a rotation re-shows the chip
     * rather than losing the Undo; a newer delete or Stop replaces it.
     */
    val pendingUndo: StateFlow<TimerUndo?> = undo.pending

    /**
     * Through the engine, so a *ringing* timer cannot be deleted into a stuck
     * ring (D2). Still no confirmation; the chip's Undo now covers the slip.
     */
    fun onDelete(timerId: Long) {
        // On the application scope, as the alarm list's is: a back press while
        // the engine lock is busy must not drop a delete the user saw happen.
        appScope.launch { engine.delete(timerId)?.let { undo.offer(TimerUndo(it, stopped = false)) } }
    }

    /**
     * The chip's Undo. Claimed first, so a double tap restores once, and
     * restored on the application scope: once claimed there is no second
     * chance, so a back press that clears this ViewModel must not drop it.
     */
    fun onUndoDelete(pending: TimerUndo) {
        if (!undo.take(pending)) return
        appScope.launch {
            if (pending.stopped) engine.undoStop(pending.timer) else engine.restore(pending.timer)
        }
    }

    /** The chip timed out: the delete or Stop stands. */
    fun onUndoExpired(pending: TimerUndo) {
        undo.take(pending)
    }

    /** Offered too long ago to show a chip for now ([UndoSlot.isStale]). */
    fun isUndoStale(pending: TimerUndo): Boolean = undo.isStale(pending)

    /** The chip is up; only its answer settles it now. */
    fun onUndoShown(pending: TimerUndo) = undo.markShown(pending)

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
