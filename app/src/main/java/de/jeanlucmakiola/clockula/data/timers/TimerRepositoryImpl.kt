package de.jeanlucmakiola.clockula.data.timers

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.time.Duration
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A running timer is anchored on the monotonic clock; the wall clock is written
 * alongside it only so a reboot has something to fall back on. Every write here
 * reads the row first *inside the same transaction* ([TimerDao.updateWithin]),
 * so the ringing service and the user cannot lose each other's edits, and a call
 * naming a timer that is no longer there is a silent no-op rather than a crash.
 */
@Singleton
class TimerRepositoryImpl @Inject constructor(
    private val dao: TimerDao,
    private val elapsedRealtimeClock: ElapsedRealtimeClock,
    private val wallClock: WallClock,
) : TimerRepository {

    override fun timers(): Flow<List<Timer>> = dao.observeAll().map(TimerMapper::toDomain)

    override fun timer(id: Long): Flow<Timer?> = dao.observeById(id).map { it?.let(TimerMapper::toDomain) }

    override suspend fun find(id: Long): Timer? = dao.findById(id)?.let(TimerMapper::toDomain)

    override suspend fun create(draft: TimerDraft): Long = dao.insert(
        TimerMapper.toEntity(draft, sortOrder = (dao.maxSortOrder() ?: -1) + 1, now = wallClock.now()),
    )

    override suspend fun rename(id: Long, label: String) = edit(id) { it.copy(label = label) }

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun start(id: Long) {
        val now = elapsedRealtimeClock.elapsedRealtime()
        val wall = wallClock.now()
        edit(id, wall) { timer ->
            if (timer.state == TimerState.RUNNING) return@edit null

            // Resuming continues the banked remainder; starting afresh takes the
            // configured duration back.
            val left = if (timer.state == TimerState.PAUSED) timer.remaining else timer.duration
            timer.anchored(left, now, wall)
        }
    }

    override suspend fun pause(id: Long) {
        val now = elapsedRealtimeClock.elapsedRealtime()
        val wall = wallClock.now()
        edit(id, wall) { timer ->
            if (timer.state != TimerState.RUNNING) return@edit null
            timer.copy(
                state = TimerState.PAUSED,
                remaining = timer.snapshotAt(now, wall).remaining,
            ).cleared()
        }
    }

    override suspend fun reset(id: Long) = edit(id) {
        it.copy(state = TimerState.IDLE, remaining = it.duration).cleared()
    }

    override suspend fun addTime(id: Long, extra: Duration) {
        val now = elapsedRealtimeClock.elapsedRealtime()
        val wall = wallClock.now()
        edit(id, wall) { timer ->
            if (timer.state == TimerState.RUNNING) {
                // Rebased on what is actually left, not on the old end anchor:
                // a timer whose anchor is already past has zero left, and the
                // user asked for `extra` more than zero — not `extra` more than
                // an anchor that has gone by.
                timer.anchored(timer.snapshotAt(now, wall).remaining + extra, now, wall)
            } else {
                // An expired timer that gains time is paused, not running: it has
                // no anchors, and the user still has to press start.
                val state = if (timer.state == TimerState.EXPIRED) TimerState.PAUSED else timer.state
                timer.copy(state = state, remaining = timer.remaining + extra)
            }
        }
    }

    override suspend fun markExpired(id: Long) = edit(id) {
        it.copy(state = TimerState.EXPIRED, remaining = Duration.ZERO).cleared()
    }

    /** Ids the table no longer holds are dropped, so the survivors number 0..n-1. */
    override suspend fun reorder(idsInOrder: List<Long>) {
        val known = dao.observeAll().first().mapTo(HashSet()) { it.id }
        dao.reorder(idsInOrder.filter { it in known })
    }

    /**
     * A reboot invalidates every monotonic anchor, and the new boot's uptime
     * eventually climbs past the stored one — at which point a dead anchor looks
     * live. The wall-clock end is the only thing a reboot leaves standing, so
     * every RUNNING timer is re-anchored from it.
     */
    override suspend fun repairAfterReboot() {
        val now = elapsedRealtimeClock.elapsedRealtime()
        val wall = wallClock.now()
        for (entity in dao.running()) {
            edit(entity.id, wall) { timer ->
                val endsAt = timer.endsAtWallClock
                    // No fallback to re-anchor from: bank what it had rather than
                    // invent a remainder.
                    ?: return@edit timer.copy(state = TimerState.PAUSED).cleared()

                val left = endsAt - wall
                if (left <= Duration.ZERO) {
                    timer.copy(state = TimerState.EXPIRED, remaining = Duration.ZERO).cleared()
                } else {
                    timer.anchored(left, now, wall)
                }
            }
        }
    }

    /**
     * The row is read, transformed and written back in one DAO transaction, so a
     * second writer racing this one cannot have its write swallowed whole. A
     * missing row, or a [transform] returning null, writes nothing.
     */
    private suspend fun edit(id: Long, now: Instant = wallClock.now(), transform: (Timer) -> Timer?) {
        dao.updateWithin(id) { entity ->
            transform(TimerMapper.toDomain(entity))?.let { TimerMapper.toEntity(it.copy(updatedAt = now)) }
        }
    }

    /** Running, with all three anchors derived from one reading of both clocks. */
    private fun Timer.anchored(left: Duration, now: Duration, wall: Instant): Timer = copy(
        state = TimerState.RUNNING,
        remaining = left,
        startedAtElapsedRealtime = now,
        endsAtElapsedRealtime = now + left,
        endsAtWallClock = wall + left,
    )

    /** Every anchor dropped — the row is no longer counting down against anything. */
    private fun Timer.cleared(): Timer = copy(
        startedAtElapsedRealtime = null,
        endsAtElapsedRealtime = null,
        endsAtWallClock = null,
    )
}
