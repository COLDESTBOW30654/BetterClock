package de.jeanlucmakiola.clockula.domain.live

import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.snapshotAt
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
        val active = timers.filter { it.state != TimerState.IDLE }
        val winner = active
            .map { it.read(elapsedRealtime, wallClock) }
            // A deadline missed costs something; a stopwatch tick missed costs
            // nothing — so expiry outranks running, which outranks paused, and
            // every timer outranks the stopwatch. Ties break the way the alarm
            // engine's do: the lower sort order, then the lower id.
            .minWithOrNull(
                compareBy<Reading> { it.mode.rank }
                    .thenBy { if (it.mode == LivePillMode.RUNNING) it.value else Duration.ZERO }
                    .thenBy { it.timer.sortOrder }
                    .thenBy { it.timer.id },
            )

        if (winner != null) {
            return LivePillState(
                subject = LivePillSubject.TimerSubject(winner.timer.id, winner.timer.label),
                mode = winner.mode,
                value = winner.value,
                otherActiveTimers = active.size - 1,
            )
        }

        if (stopwatch.state == StopwatchState.IDLE) return null
        // The snapshot, not the stored row: a run whose anchor did not survive a
        // reboot reads as paused at what it banked rather than as running.
        val snapshot = stopwatch.snapshotAt(elapsedRealtime)
        return LivePillState(
            subject = LivePillSubject.StopwatchSubject,
            mode = if (snapshot.isRunning) LivePillMode.RUNNING else LivePillMode.PAUSED,
            value = snapshot.elapsed,
            otherActiveTimers = 0,
        )
    }

    /** One timer as the pill would show it, read through the snapshot. */
    private data class Reading(val timer: Timer, val mode: LivePillMode, val value: Duration)

    private val LivePillMode.rank: Int
        get() = when (this) {
            LivePillMode.EXPIRED -> 0
            LivePillMode.RUNNING -> 1
            LivePillMode.PAUSED -> 2
        }

    private fun Timer.read(elapsedRealtime: Duration, wallClock: Instant): Reading {
        if (state == TimerState.PAUSED) return Reading(this, LivePillMode.PAUSED, remaining)

        val snapshot = snapshotAt(elapsedRealtime, wallClock)
        return when {
            // Reached zero: the pill flips before M6's expiry write lands, so it
            // never shows a live timer counting into negative time.
            snapshot.hasExpired -> Reading(this, LivePillMode.EXPIRED, Duration.ZERO)
            snapshot.isRunning -> Reading(this, LivePillMode.RUNNING, snapshot.remaining)
            // Neither: a corrupt row. Show what it last banked, and let the user
            // start it again rather than throwing inside a list.
            else -> Reading(this, LivePillMode.PAUSED, snapshot.remaining)
        }
    }
}
