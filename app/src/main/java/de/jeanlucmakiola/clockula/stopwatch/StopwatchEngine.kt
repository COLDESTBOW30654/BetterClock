package de.jeanlucmakiola.clockula.stopwatch

import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchLaps
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchNotificationPolicy
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchNotificationState
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchReadings
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.system.RebootRepair
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The stopwatch's analogue of `AlarmEngine` and `TimerEngine`: plain Kotlin, no
 * `android.*` import ever, reaching the platform through one seam it does not
 * implement (D1, D2).
 *
 * It is deliberately much smaller than [de.jeanlucmakiola.clockula.timer.TimerEngine],
 * because the stopwatch has less to own: nothing has a deadline, so there is no
 * `AlarmManager` registration and no wake lock; nothing expires, so there is no
 * ring and no arbitration; and there is one record rather than N rows. What it
 * does have is a foreground service and four verbs reachable from the shade with
 * no ViewModel in sight — which is why the verbs live here and not on a screen.
 *
 * Like the other two it is not driven by a Flow: [resync] is called explicitly,
 * from the app class, the receivers, the service and the ViewModels — threads
 * that know nothing about each other, which is what the one `Mutex` is for.
 */
@Singleton
class StopwatchEngine @Inject constructor(
    private val stopwatch: StopwatchRepository,
    private val service: StopwatchServiceHandle,
    private val rebootRepair: RebootRepair,
    private val elapsed: ElapsedRealtimeClock,
    private val wall: WallClock,
) {
    /**
     * A `Mutex` is not reentrant, so exactly one layer takes it: the public
     * entry points below. Every private `…Locked` body assumes it is held.
     */
    private val lock = Mutex()

    /** From IDLE a fresh run with its laps cleared, from PAUSED a resume. No-op when RUNNING. */
    suspend fun start(): Unit = lock.withLock {
        val run = stopwatch.currentRun()
        // A no-op is a no-op all the way down: a button pressed against a stale
        // notification must not re-post one, let alone restart the service.
        if (modeOf(run) == StopwatchState.RUNNING) return@withLock
        if (run.state == StopwatchState.RUNNING) {
            // Stored RUNNING but reading PAUSED: an anchor that did not survive a
            // reboot, which every surface already draws as paused with a Resume
            // button (D6). Resume must therefore resume, not hit the repository's
            // "already running" no-op — so bank the reading first, exactly as the
            // repair would have.
            stopwatch.pause()
        }
        stopwatch.start()
        syncLocked()
    }

    /** No-op unless the stopwatch *reads* RUNNING. */
    suspend fun pause(): Unit = lock.withLock {
        if (modeOf(stopwatch.currentRun()) != StopwatchState.RUNNING) return@withLock
        stopwatch.pause()
        // Still up, not down: dropping the notification on pause would leave a
        // user who paused from the shade with no way to resume (D15).
        syncLocked()
    }

    /** Null when not RUNNING, or when [StopwatchLaps.MAX] laps already exist (D14). */
    suspend fun lap(): Lap? = lock.withLock {
        if (modeOf(stopwatch.currentRun()) != StopwatchState.RUNNING) return@withLock null
        // Counted rather than listed: an unbounded table behind a button that can
        // be held down is a storage leak, and appending a lap must not have to
        // materialise 999 rows to find that out.
        if (stopwatch.lapCount() >= StopwatchLaps.MAX) return@withLock null

        val lap = stopwatch.lap()
        syncLocked()
        lap
    }

    /** Back to IDLE at zero; deletes every lap; takes the service down. */
    suspend fun reset(): Unit = lock.withLock {
        stopwatch.reset()
        syncLocked()
    }

    /** Match the service to "the stopwatch is active". Writes nothing. */
    suspend fun resync(): Unit = lock.withLock { syncLocked() }

    /** The reboot repair (idempotent within a boot), then a resync (D17). */
    suspend fun onBootCompleted(): Unit = lock.withLock {
        // The boot-id gate makes the second and third call of a boot a no-op, so
        // no engine depends on another's ordering.
        rebootRepair.repairIfRebooted()
        syncLocked()
    }

    /**
     * A clock change. **Writes nothing** — the reading is monotonic, so it cannot
     * move. The resync exists only so the service re-posts with a freshly derived
     * chronometer base (D4, D17).
     */
    suspend fun onSystemTimeChanged(): Unit = lock.withLock { syncLocked() }

    /** Everything the service must show. Null ⇒ nothing active ⇒ stop (D4). */
    suspend fun notificationState(): StopwatchNotificationState? = lock.withLock {
        val run = stopwatch.currentRun()
        StopwatchNotificationPolicy.stateFor(
            run = run,
            // Asked only when there is something to show it on.
            lapCount = if (StopwatchReadings.isActive(run)) stopwatch.lapCount() else 0,
            elapsedRealtime = elapsed.elapsedRealtime(),
            now = wall.now(),
        )
    }

    /**
     * The mode every surface is showing — the snapshot's, never the stored row's
     * (D6). A verb that guarded on the row would offer the user a Resume button
     * whose handler did nothing while a stale record existed.
     */
    private fun modeOf(run: StopwatchRun): StopwatchState =
        StopwatchReadings.of(run, elapsed.elapsedRealtime()).mode

    private suspend fun syncLocked() {
        service.sync(StopwatchReadings.isActive(stopwatch.currentRun()))
    }
}
