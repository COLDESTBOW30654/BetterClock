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

    /** Starts an IDLE/EXPIRED timer from its configured duration, resumes a PAUSED one. No-op when RUNNING. */
    suspend fun start(id: Long)
    suspend fun pause(id: Long)

    /** Back to IDLE with the full configured duration; clears every anchor. */
    suspend fun reset(id: Long)

    /** "+1 min": extends the remaining time only — [Timer.duration] is untouched. */
    suspend fun addTime(id: Long, extra: Duration)

    /** The ringing service calls this when a timer reaches zero. */
    suspend fun markExpired(id: Long)

    suspend fun reorder(idsInOrder: List<Long>)

    /**
     * Rewrites every RUNNING timer's monotonic anchors from its wall-clock
     * fallback. Call once at the top of a new boot, before the new uptime can
     * climb past a stored anchor. A timer already past its wall-clock end
     * becomes EXPIRED; one with no wall-clock fallback becomes PAUSED at its
     * banked remaining.
     */
    suspend fun repairAfterReboot()
}
