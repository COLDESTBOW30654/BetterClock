package de.jeanlucmakiola.clockula.domain

import kotlin.time.Duration

enum class StopwatchState { IDLE, RUNNING, PAUSED }

/**
 * The stopwatch's persisted run record. Carries **no wall-clock value at all**:
 * a stopwatch is monotonic time and nothing else.
 */
data class StopwatchRun(
    val state: StopwatchState = StopwatchState.IDLE,
    val accumulated: Duration = Duration.ZERO,
    val startedAtElapsedRealtime: Duration? = null,
    val lastLapCumulative: Duration = Duration.ZERO,
)

data class StopwatchSnapshot(
    val elapsed: Duration,
    val isRunning: Boolean,
    val anchorIsStale: Boolean,
)

/** One recorded lap. [index] is 1-based and is the lap's identity. */
data class Lap(
    val index: Int,
    val split: Duration,
    val cumulative: Duration,
)

/** Resolve against the monotonic clock. Never throws. */
fun StopwatchRun.snapshotAt(elapsedRealtime: Duration): StopwatchSnapshot = when {
    state == StopwatchState.IDLE -> StopwatchSnapshot(Duration.ZERO, false, anchorIsStale = false)
    state == StopwatchState.PAUSED -> StopwatchSnapshot(accumulated, false, anchorIsStale = false)
    // RUNNING from here: no anchor, or a monotonic clock that has gone backwards,
    // both mean the current segment is unknowable. Discard it rather than guess —
    // a stopwatch has no wall-clock fallback, by design.
    startedAtElapsedRealtime == null -> StopwatchSnapshot(accumulated, false, anchorIsStale = true)
    elapsedRealtime < startedAtElapsedRealtime ->
        StopwatchSnapshot(accumulated, false, anchorIsStale = true)
    else -> StopwatchSnapshot(
        elapsed = accumulated + (elapsedRealtime - startedAtElapsedRealtime),
        isRunning = true,
        anchorIsStale = false,
    )
}
