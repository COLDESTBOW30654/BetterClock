package de.jeanlucmakiola.clockula.domain.stopwatch

import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import kotlin.time.Duration
import kotlin.time.Instant

enum class StopwatchNotificationAction { LAP, PAUSE, RESUME, RESET }

data class StopwatchNotificationState(
    val running: Boolean,
    val elapsed: Duration,
    /** `now - elapsed`. Non-null exactly while running. **Derived, never stored** (D4). */
    val chronometerBase: Instant?,
    /** Never negative. */
    val lapCount: Int,
    val actions: List<StopwatchNotificationAction>,
)

object StopwatchNotificationPolicy {

    /** Null when the run is IDLE — nothing active, so the service stops itself. */
    fun stateFor(
        run: StopwatchRun,
        lapCount: Int,
        elapsedRealtime: Duration,
        now: Instant,
    ): StopwatchNotificationState? {
        if (!StopwatchReadings.isActive(run)) return null

        val reading = StopwatchReadings.of(run, elapsedRealtime)
        val running = reading.mode == StopwatchState.RUNNING
        return StopwatchNotificationState(
            running = running,
            elapsed = reading.elapsed,
            // The platform renders the ticking, so the service posts once per
            // state change rather than sixty times a second. The base is derived
            // here and never stored — the record carries no wall-clock field.
            chronometerBase = (now - reading.elapsed).takeIf { running },
            lapCount = lapCount.coerceAtLeast(0),
            // The same pair the tab's controls offer for that mode — one
            // vocabulary, two surfaces.
            actions = if (running) {
                listOf(StopwatchNotificationAction.LAP, StopwatchNotificationAction.PAUSE)
            } else {
                listOf(StopwatchNotificationAction.RESUME, StopwatchNotificationAction.RESET)
            },
        )
    }
}
