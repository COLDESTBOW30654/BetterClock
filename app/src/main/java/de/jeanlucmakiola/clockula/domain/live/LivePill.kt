package de.jeanlucmakiola.clockula.domain.live

import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchReadings
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.timer.TimerReadings
import kotlin.time.Duration
import kotlin.time.Instant

/** What the live pill is currently about. */
sealed interface LivePillSubject {
    data class TimerSubject(val timerId: Long, val label: String) : LivePillSubject
    data object StopwatchSubject : LivePillSubject
}

enum class LivePillMode { RUNNING, PAUSED, EXPIRED }

data class LivePillState(
    val subject: LivePillSubject,
    val mode: LivePillMode,
    /** Remaining for a timer, elapsed for the stopwatch. Never negative. */
    val value: Duration,
    /** Other *active* timers — active timers minus this one, floored at zero. */
    val otherActiveTimers: Int,
) {
    /** False for [LivePillMode.EXPIRED]: there is nothing left to pause. */
    val canPause: Boolean get() = mode != LivePillMode.EXPIRED
}

/** The pill's whole decision: which subject the user needs to see, and how. */
object LivePillSelector {

    /** Null when nothing is active. Pure: never writes, never throws. */
    fun select(
        timers: List<Timer>,
        stopwatch: StopwatchRun,
        elapsedRealtime: Duration,
        wallClock: Instant,
    ): LivePillState? {
        // Active, not running: a timer the user paused from the pill must keep
        // the pill, or the control vanishes under the thumb that used it.
        //
        // The precedence itself is `TimerReadings`', not the pill's own: the
        // pill, the notification and the ring all have to answer "which of
        // several running things does the user need to see", and three copies
        // of one comparator is how they start disagreeing (M6 D7).
        val active = TimerReadings.active(timers, elapsedRealtime, wallClock)
        val winner = TimerReadings.subject(active)

        if (winner != null) {
            return LivePillState(
                subject = LivePillSubject.TimerSubject(winner.timer.id, winner.timer.label),
                mode = winner.mode.toPillMode(),
                value = winner.remaining,
                otherActiveTimers = active.size - 1,
            )
        }

        if (!StopwatchReadings.isActive(stopwatch)) return null
        // The reading, not the stored row, and not a second copy of it: the pill,
        // the notification and the tab all ask "what does this read right now",
        // and `StopwatchReadings` is the one answer (M7 D6). A run whose anchor
        // did not survive a reboot reads as paused at what it banked.
        val reading = StopwatchReadings.of(stopwatch, elapsedRealtime)
        return LivePillState(
            subject = LivePillSubject.StopwatchSubject,
            mode = if (reading.mode == StopwatchState.RUNNING) {
                LivePillMode.RUNNING
            } else {
                LivePillMode.PAUSED
            },
            value = reading.elapsed,
            otherActiveTimers = 0,
        )
    }

    /**
     * The pill keeps its own three-valued vocabulary — it has a stopwatch to
     * describe too — mapped from the read mode in one total `when`. IDLE is
     * unreachable here because `active` has already dropped it; showing what
     * the row banked is the harmless answer if it ever arrives.
     */
    private fun TimerMode.toPillMode(): LivePillMode = when (this) {
        TimerMode.EXPIRED -> LivePillMode.EXPIRED
        TimerMode.RUNNING -> LivePillMode.RUNNING
        TimerMode.PAUSED, TimerMode.IDLE -> LivePillMode.PAUSED
    }
}
