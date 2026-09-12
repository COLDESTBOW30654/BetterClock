package de.jeanlucmakiola.clockula.domain.timer

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The sweep and the single AlarmManager slot's value (D5).
 *
 * Both answers come from [snapshotAt] and never from the raw
 * `endsAtElapsedRealtime`, so a row whose anchor did not survive a reboot is
 * read from its wall-clock fallback instead of from a dead anchor — one rule,
 * no branch.
 */
object TimerExpiry {

    /** Timers stored RUNNING whose snapshot has reached zero, in subject order. */
    fun dueIds(timers: List<Timer>, elapsedRealtime: Duration, wallClock: Instant): List<Long> =
        TimerReadings.active(timers, elapsedRealtime, wallClock)
            .filter { it.timer.state == TimerState.RUNNING && it.mode == TimerMode.EXPIRED }
            .map { it.timer.id }

    /** The earliest *elapsed-realtime* deadline still ahead, or null. Derived from the snapshot. */
    fun nextDeadline(
        timers: List<Timer>,
        elapsedRealtime: Duration,
        wallClock: Instant,
    ): Duration? = timers
        .filter { it.state == TimerState.RUNNING }
        .mapNotNull { timer ->
            val snapshot = timer.snapshotAt(elapsedRealtime, wallClock)
            if (snapshot.isRunning) elapsedRealtime + snapshot.remaining else null
        }
        .minOrNull()
}
