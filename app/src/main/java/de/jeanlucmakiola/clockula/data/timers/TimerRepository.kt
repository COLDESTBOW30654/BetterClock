package de.jeanlucmakiola.clockula.data.timers

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerDraft
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration

interface TimerRepository {
    fun timers(): Flow<List<Timer>>
    fun timer(id: Long): Flow<Timer?>
    suspend fun find(id: Long): Timer?
    suspend fun create(draft: TimerDraft): Long
    suspend fun rename(id: Long, label: String)
    suspend fun delete(id: Long)

    /**
     * Puts a deleted timer back under its own id, anchors and place in the
     * list — the Undo after a delete. False, writing nothing, should that id
     * be taken (`timers.id` is `AUTOINCREMENT`, so no new timer can have it).
     */
    suspend fun restore(timer: Timer): Boolean

    /**
     * Writes [timer] back exactly as given, over the row with its id or in
     * its place if that row is gone — the Undo after a Stop, which reset the
     * row (or deleted it, for a transient timer) rather than removing it.
     */
    suspend fun putBack(timer: Timer)

    /** Starts an IDLE/EXPIRED timer from its configured duration, resumes a PAUSED one. No-op when RUNNING. */
    suspend fun start(id: Long)
    suspend fun pause(id: Long)

    /** Back to IDLE with the full configured duration; clears every anchor. */
    suspend fun reset(id: Long)

    /**
     * A signed adjustment measured from the tap: a RUNNING timer is rebased on what is
     * actually left, a PAUSED one keeps its pause, an **EXPIRED one resumes with
     * exactly [extra] left** for a positive adjustment, and an IDLE one is a silent no-op.
     * Subtraction that would leave zero or less is a no-op.
     * [Timer.duration] is untouched on every branch, so [reset] still returns
     * the timer to the length the user configured (M6 D12).
     */
    suspend fun addTime(id: Long, extra: Duration)

    /** The ringing service calls this when a timer reaches zero. */
    suspend fun markExpired(id: Long)

    /**
     * No-op unless the timer is IDLE (D3): changing the configured length of a
     * countdown that is already running is ambiguous, and every answer is a
     * surprise. Sets `remaining` to match. Clamped at zero.
     */
    suspend fun setDuration(id: Long, duration: Duration)

    /** Normalised through `Ringtones`; blank becomes null. Touches no anchor. */
    suspend fun setRingtoneUri(id: Long, uri: String?)

    suspend fun reorder(idsInOrder: List<Long>)

    /**
     * Rewrites every RUNNING timer's wall-clock fallback from what its
     * monotonic anchor says is left. Call on a clock or zone change: the
     * elapsed-realtime anchors are authoritative and must not move, but
     * `endsAtWallClock` is a wall-clock instant the change has just
     * invalidated — and it is both the notification's chronometer base and the
     * reboot fallback, so leaving it stale makes a running timer read finished
     * and a reboot ring it at the wrong minute (M6 D4, D19).
     *
     * A row whose monotonic anchor is already stale is left alone:
     * [repairAfterReboot] owns that case, and its remainder is read *from* the
     * fallback, so re-deriving the fallback from it would be circular.
     */
    suspend fun reanchorWallClocks()

    /**
     * Rewrites every RUNNING timer's monotonic anchors from its wall-clock
     * fallback. Call once at the top of a new boot, before the new uptime can
     * climb past a stored anchor. A timer already past its wall-clock end
     * becomes EXPIRED; one with no wall-clock fallback becomes PAUSED at its
     * banked remaining.
     */
    suspend fun repairAfterReboot()
}
