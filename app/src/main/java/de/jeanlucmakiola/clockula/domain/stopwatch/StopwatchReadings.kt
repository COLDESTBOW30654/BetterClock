package de.jeanlucmakiola.clockula.domain.stopwatch

import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import kotlin.time.Duration

/** What the stopwatch reads *now* — from the snapshot, never from the stored row (D6). */
data class StopwatchReading(
    /** IDLE, RUNNING or PAUSED. A stale RUNNING record reads PAUSED. */
    val mode: StopwatchState,
    /** Never negative. Zero when IDLE. */
    val elapsed: Duration,
    /** The in-progress lap's running split, floored at zero (D11). */
    val currentLapSplit: Duration,
    val anchorIsStale: Boolean,
)

object StopwatchReadings {

    /** Pure; never throws. */
    fun of(run: StopwatchRun, elapsedRealtime: Duration): StopwatchReading {
        if (run.state == StopwatchState.IDLE) {
            // An idle record carrying an accumulated value is corrupt; zero is
            // what an idle stopwatch reads, whatever the bytes say.
            return StopwatchReading(
                mode = StopwatchState.IDLE,
                elapsed = Duration.ZERO,
                currentLapSplit = Duration.ZERO,
                anchorIsStale = false,
            )
        }

        val snapshot = run.snapshotAt(elapsedRealtime)
        // Floored at the last lap's total as well as at zero. A lap recorded
        // inside a segment the reboot repair later discarded keeps its own
        // cumulative, and a readout that sits *below* a lap the same run printed
        // is not a readout anyone can believe — the lap is a real measurement,
        // so the run is at least that far along. The laps themselves are never
        // deleted to make the arithmetic tidy (D11).
        val elapsed = snapshot.elapsed
            .coerceAtLeast(run.lastLapCumulative)
            .coerceAtLeast(Duration.ZERO)
        return StopwatchReading(
            // The mode is the snapshot's, not the row's: a RUNNING record whose
            // anchor did not survive a reboot reads PAUSED at what it banked.
            mode = if (snapshot.isRunning) StopwatchState.RUNNING else StopwatchState.PAUSED,
            elapsed = elapsed,
            // Never negative: the floor above already guarantees it, and the
            // clamp says so where a reader will look for it (D11).
            currentLapSplit = (elapsed - run.lastLapCumulative).coerceAtLeast(Duration.ZERO),
            anchorIsStale = snapshot.anchorIsStale,
        )
    }

    /** The one "active" predicate: anything but IDLE (D15). */
    fun isActive(run: StopwatchRun): Boolean = run.state != StopwatchState.IDLE
}
