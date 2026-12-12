package de.jeanlucmakiola.clockula.domain.timer

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import kotlin.time.Duration
import kotlin.time.Instant

/** How a timer *reads* right now, from its snapshot — not how it is stored (D7). */
enum class TimerMode { IDLE, RUNNING, PAUSED, EXPIRED }

data class TimerReading(
    val timer: Timer,
    val mode: TimerMode,
    /** Remaining. Never negative; zero for EXPIRED. */
    val remaining: Duration,
)

/** The app's one timer precedence, shared by the pill, the notification and the ring (D7). */
object TimerReadings {

    fun of(timer: Timer, elapsedRealtime: Duration, wallClock: Instant): TimerReading {
        // A row stored RUNNING that has reached zero *reads* EXPIRED, and one
        // whose anchors are gone reads PAUSED at what it banked: conflating the
        // stored state with the read mode is how a readout starts lying.
        if (timer.state == TimerState.PAUSED) {
            return TimerReading(timer, TimerMode.PAUSED, timer.remaining)
        }
        if (timer.state == TimerState.IDLE) {
            return TimerReading(timer, TimerMode.IDLE, timer.remaining)
        }

        val snapshot = timer.snapshotAt(elapsedRealtime, wallClock)
        return when {
            snapshot.hasExpired -> TimerReading(timer, TimerMode.EXPIRED, Duration.ZERO)
            snapshot.isRunning -> TimerReading(timer, TimerMode.RUNNING, snapshot.remaining)
            // Neither: a corrupt row. Show what it last banked and let the user
            // start it again rather than throwing inside a list.
            else -> TimerReading(timer, TimerMode.PAUSED, snapshot.remaining)
        }
    }

    /**
     * Non-IDLE readings, in subject order: expired, then running (least
     * remaining), then paused; ties `sortOrder` then `id`.
     *
     * A deadline missed costs something and a paused countdown costs nothing,
     * so expiry outranks running, which outranks paused. This is M4's pill
     * ordering, extracted verbatim — `LivePillSelectorTest` passing unmodified
     * is the proof (D7).
     */
    fun active(
        timers: List<Timer>,
        elapsedRealtime: Duration,
        wallClock: Instant,
    ): List<TimerReading> = timers
        .map { of(it, elapsedRealtime, wallClock) }
        .filterNot { it.mode == TimerMode.IDLE }
        .sortedWith(
            compareBy<TimerReading> { it.mode.rank }
                // Only a running timer is ranked by what is left: within the
                // paused group the tie-break is the storage order, not a
                // remainder nobody is counting down.
                .thenBy { if (it.mode == TimerMode.RUNNING) it.remaining else Duration.ZERO }
                .thenBy { it.timer.sortOrder }
                .thenBy { it.timer.id },
        )

    /** The first of [active], or null. */
    fun subject(readings: List<TimerReading>): TimerReading? = readings.firstOrNull()

    /**
     * How long ago [reading] finished, for the ring screen's count-up (#41);
     * null unless it is EXPIRED and the moment is known. A row that still
     * says RUNNING ended at its elapsed-realtime anchor, unless a reboot has
     * made that stale; otherwise the wall-clock end the row kept is the answer.
     */
    fun overtime(reading: TimerReading, elapsedRealtime: Duration, wallClock: Instant): Duration? {
        if (reading.mode != TimerMode.EXPIRED) return null
        val timer = reading.timer
        val startedAt = timer.startedAtElapsedRealtime
        val endsAt = timer.endsAtElapsedRealtime
        val ago = if (timer.state == TimerState.RUNNING && startedAt != null && endsAt != null && elapsedRealtime >= startedAt) {
            elapsedRealtime - endsAt
        } else {
            timer.endsAtWallClock?.let { wallClock - it } ?: return null
        }
        return ago.coerceAtLeast(Duration.ZERO)
    }

    /** [active] filtered to EXPIRED, order preserved. */
    fun expired(readings: List<TimerReading>): List<TimerReading> =
        readings.filter { it.mode == TimerMode.EXPIRED }

    private val TimerMode.rank: Int
        get() = when (this) {
            TimerMode.EXPIRED -> 0
            TimerMode.RUNNING -> 1
            TimerMode.PAUSED -> 2
            TimerMode.IDLE -> 3
        }
}
