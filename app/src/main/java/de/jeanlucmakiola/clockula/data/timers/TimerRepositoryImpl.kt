package de.jeanlucmakiola.clockula.data.timers

import de.jeanlucmakiola.clockula.domain.Ringtones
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

    override suspend fun restore(timer: Timer): Boolean =
        dao.insertIfAbsent(TimerMapper.toEntity(timer)) != -1L

    override suspend fun putBack(timer: Timer) {
        val entity = TimerMapper.toEntity(timer)
        if (dao.findById(timer.id) != null) dao.updateWithin(timer.id) { entity } else dao.insertIfAbsent(entity)
    }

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

    /**
     * One rule for all three live states: the signed adjustment is measured **from the
     * tap**, never from an anchor that has gone by. [Timer.duration] is never
     * moved, so `reset` still returns the timer to the length the user
     * configured (M6 D12).
     *
     * | Before | After |
     * |---|---|
     * | RUNNING | still running, rebased on `snapshot.remaining + extra` if positive |
     * | PAUSED | still paused, `remaining + extra` if positive |
     * | EXPIRED | **RUNNING with exactly `extra` left** for positive additions |
     * | IDLE | nothing. A stale notification action is a silent no-op |
     */
    override suspend fun addTime(id: Long, extra: Duration) {
        if (extra == Duration.ZERO) return
        val now = elapsedRealtimeClock.elapsedRealtime()
        val wall = wallClock.now()
        edit(id, wall) { timer ->
            when (timer.state) {
                // Rebased on what is actually left, not on the old end anchor:
                // a timer whose anchor is already past has zero left, and the
                // user asked for `extra` more than zero — not `extra` more than
                // an anchor that has gone by.
                TimerState.RUNNING -> {
                    val left = timer.snapshotAt(now, wall).remaining + extra
                    if (left <= Duration.ZERO) null else timer.anchored(left, now, wall)
                }

                // The same sentence, with the anchor that has gone by being the
                // expiry itself: "+1 min" on a timer that has just rung is the
                // commonest gesture in a timer app, and a second tap on Start is
                // a papercut. Resuming here is also the only way to avoid
                // emitting an intermediate PAUSED frame to the pill and the row.
                TimerState.EXPIRED -> if (extra > Duration.ZERO) timer.anchored(extra, now, wall) else null

                TimerState.PAUSED -> {
                    val left = timer.remaining + extra
                    if (left <= Duration.ZERO) null else timer.copy(remaining = left)
                }

                TimerState.IDLE -> null
            }
        }
    }

    override suspend fun markExpired(id: Long) = edit(id) {
        // The anchors stay, as the moment it finished on both clocks: the ring
        // screen counts up from them (#41). Nothing reads an EXPIRED row's
        // anchors as a countdown.
        it.copy(state = TimerState.EXPIRED, remaining = Duration.ZERO)
    }

    override suspend fun setDuration(id: Long, duration: Duration) = edit(id) { timer ->
        // Refused unless IDLE: changing the configured length of a countdown
        // that is already running is ambiguous, and every answer is a surprise
        // (M6 D3). The editor hides the keypad for a non-idle timer, so this is
        // here for a stale caller.
        if (timer.state != TimerState.IDLE) return@edit null
        val length = duration.coerceAtLeast(Duration.ZERO)
        timer.copy(duration = length, remaining = length)
    }

    override suspend fun setRingtoneUri(id: Long, uri: String?) = edit(id) {
        it.copy(ringtoneUri = Ringtones.normalise(uri))
    }

    /** Ids the table no longer holds are dropped, so the survivors number 0..n-1. */
    override suspend fun reorder(idsInOrder: List<Long>) {
        val known = dao.observeAll().first().mapTo(HashSet()) { it.id }
        dao.reorder(idsInOrder.filter { it in known })
    }

    /**
     * A clock change invalidates the opposite anchor from a reboot: the
     * monotonic ones still hold, and the wall-clock fallback — the notification's
     * chronometer base and the reboot fallback — is the one that has moved. It
     * is re-derived from what the monotonic anchor says is left, so the two
     * agree again (M6 D4, D19).
     */
    override suspend fun reanchorWallClocks() {
        val now = elapsedRealtimeClock.elapsedRealtime()
        val wall = wallClock.now()
        for (entity in dao.running()) {
            edit(entity.id, wall) { timer ->
                val snapshot = timer.snapshotAt(now, wall)
                // A stale anchor is a reboot `repairAfterReboot` has not run for
                // yet, and its remainder is read *from* the wall-clock fallback:
                // re-deriving the fallback from it would be circular.
                if (snapshot.anchorIsStale || !snapshot.isRunning) return@edit null
                val endsAt = wall + snapshot.remaining
                // No clock change, no write — so a resync that changed nothing
                // emits nothing to the row and the pill.
                if (endsAt == timer.endsAtWallClock) return@edit null
                timer.copy(endsAtWallClock = endsAt)
            }
        }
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
        // A finished timer's monotonic end belonged to the last boot, and the
        // new uptime would one day climb past it and read as this boot's: only
        // its wall-clock end is kept (#41).
        for (entity in dao.expired()) {
            edit(entity.id, wall) { timer ->
                if (timer.startedAtElapsedRealtime == null && timer.endsAtElapsedRealtime == null) return@edit null
                timer.expired(timer.endsAtWallClock)
            }
        }
        for (entity in dao.running()) {
            edit(entity.id, wall) { timer ->
                val endsAt = timer.endsAtWallClock
                    // No fallback to re-anchor from: bank what it had rather than
                    // invent a remainder.
                    ?: return@edit timer.copy(state = TimerState.PAUSED).cleared()

                val left = endsAt - wall
                if (left <= Duration.ZERO) {
                    timer.copy(state = TimerState.EXPIRED, remaining = Duration.ZERO).expired(endsAt)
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

    /**
     * Cleared, except that the wall-clock end stays as the moment it
     * finished, for a timer whose monotonic anchors belong to an earlier boot:
     * the ring screen counts how long ago that was (#41).
     */
    private fun Timer.expired(endedAt: Instant?): Timer = cleared().copy(endsAtWallClock = endedAt)
}
