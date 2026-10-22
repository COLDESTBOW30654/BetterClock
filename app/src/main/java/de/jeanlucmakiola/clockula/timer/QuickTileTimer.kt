package de.jeanlucmakiola.clockula.timer

import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.QuickTileStateStore
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.tile.QuickTimerTileModel
import de.jeanlucmakiola.clockula.domain.tile.QuickTimerTilePresenter
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The quick-timer Quick Settings tile's state and its one tap (#26), with no
 * Android type in sight: `tile/QuickTimerTileService.kt` only renders [model]
 * and forwards the click here.
 *
 * At rest a tap creates a transient timer at the tile's duration, remembers
 * its id and starts it — the same create-then-start as `QuickTimerReceiver`
 * and the Timers screen's quick start. On an active timer a tap resets it,
 * which for a transient timer means stop (or stop ringing) and delete, so the
 * tile is at rest again: the widget's second tap. Everything goes through the
 * [TimerEngine], so the AlarmManager slot and the foreground service follow
 * exactly as they do for every other path.
 */
@Singleton
class QuickTileTimer @Inject constructor(
    private val timers: TimerRepository,
    private val engine: TimerEngine,
    private val settings: SettingsPrefs,
    private val state: QuickTileStateStore,
    private val elapsed: ElapsedRealtimeClock,
    private val wall: WallClock,
) {

    /** Re-derived on every write that could change it — never on a tick. */
    val model: Flow<QuickTimerTileModel> = combine(
        settings.quickTileDuration,
        state.timerId,
        timers.timers(),
    ) { duration, timerId, all ->
        QuickTimerTilePresenter.present(duration, timerId, all, elapsed.elapsedRealtime(), wall.now())
    }

    /**
     * Serialised, so a double tap's second half sees the first half's timer
     * instead of starting another one the tile could not show.
     */
    suspend fun onTap(): Unit = mutex.withLock {
        when (val current = model.first()) {
            is QuickTimerTileModel.AtRest -> {
                dropStrandedTimer()
                val id = timers.create(TimerDraft(duration = current.duration, deleteAfterUse = true))
                // Remembered before it starts, so a start that throws, or a
                // process that dies in between, never leaves a running timer
                // the tile can neither see nor stop. It also makes the start
                // the last write, the one `WidgetSync` redraws the tile on.
                state.setTimerId(id)
                engine.start(id)
            }
            is QuickTimerTileModel.Active -> reset(current.timerId)
        }
    }

    /**
     * A transient timer the tile created but never got running — a start that
     * threw, or a process that died in between — would sit idle in the Timers
     * list for good, since only a reset deletes one and a reset of an idle
     * timer does nothing. The next tap clears it before making another.
     */
    private suspend fun dropStrandedTimer() {
        val id = state.currentTimerId() ?: return
        val timer = timers.find(id) ?: return
        if (timer.deleteAfterUse && timer.state == TimerState.IDLE) engine.delete(id)
    }

    private suspend fun reset(timerId: Long) {
        engine.reset(timerId)
        state.setTimerId(null)
    }

    private val mutex = Mutex()
}
