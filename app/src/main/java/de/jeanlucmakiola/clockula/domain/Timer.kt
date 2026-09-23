package de.jeanlucmakiola.clockula.domain

import kotlin.time.Duration
import kotlin.time.Instant

enum class TimerState { IDLE, RUNNING, PAUSED, EXPIRED }

/**
 * One timer as stored. [endsAtElapsedRealtime] is authoritative while running;
 * [endsAtWallClock] is the post-reboot fallback only.
 */
data class Timer(
    val id: Long,
    val label: String,
    val duration: Duration,
    val state: TimerState,
    val remaining: Duration,
    val startedAtElapsedRealtime: Duration?,
    val endsAtElapsedRealtime: Duration?,
    val endsAtWallClock: Instant?,
    val ringtoneUri: String?,
    val sortOrder: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** A transient timer the `AlarmClock` contract asked for: deleted once it is dismissed (M9 D10). */
    val deleteAfterUse: Boolean,
)

data class TimerDraft(
    val duration: Duration,
    val label: String = "",
    val ringtoneUri: String? = null,
    val deleteAfterUse: Boolean = false,
)

/** What a [Timer] reads as *right now*. [remaining] is never negative. */
data class TimerSnapshot(
    val remaining: Duration,
    val isRunning: Boolean,
    val hasExpired: Boolean,
    val anchorIsStale: Boolean,
)

/**
 * Resolve this timer against both clocks. [wallClock] is consulted **only**
 * when the elapsed-realtime anchor is stale — i.e. after a reboot. Never throws.
 */
fun Timer.snapshotAt(elapsedRealtime: Duration, wallClock: Instant): TimerSnapshot {
    if (state != TimerState.RUNNING) {
        return when (state) {
            TimerState.EXPIRED -> TimerSnapshot(Duration.ZERO, false, hasExpired = true, anchorIsStale = false)
            else -> TimerSnapshot(remaining, false, hasExpired = false, anchorIsStale = false)
        }
    }

    val startedAt = startedAtElapsedRealtime
    val endsAt = endsAtElapsedRealtime
    // A row that says RUNNING without both anchors is corrupt, not stale-by-reboot;
    // read it as whatever it last banked rather than throwing inside a list.
    if (startedAt == null || endsAt == null) {
        return TimerSnapshot(remaining, false, hasExpired = remaining == Duration.ZERO, anchorIsStale = true)
    }

    // Staleness is decided monotonically: elapsedRealtime() never decreases within
    // one boot, so only a reboot can put it behind the start anchor. A user moving
    // the system clock therefore cannot make a running timer look stale.
    if (elapsedRealtime < startedAt) {
        val endsAtWall = endsAtWallClock
            ?: return TimerSnapshot(Duration.ZERO, false, hasExpired = true, anchorIsStale = true)
        val left = (endsAtWall - wallClock).coerceAtLeast(Duration.ZERO)
        return TimerSnapshot(left, left > Duration.ZERO, left == Duration.ZERO, anchorIsStale = true)
    }

    val left = (endsAt - elapsedRealtime).coerceAtLeast(Duration.ZERO)
    return TimerSnapshot(left, left > Duration.ZERO, left == Duration.ZERO, anchorIsStale = false)
}
