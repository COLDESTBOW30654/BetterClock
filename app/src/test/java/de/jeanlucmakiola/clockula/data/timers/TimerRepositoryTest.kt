package de.jeanlucmakiola.clockula.data.timers

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.FakeTimerDao
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import de.jeanlucmakiola.clockula.testing.T0
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A running timer is anchored on the monotonic clock. Moving the system clock
 * must not move it — that is the milestone's headline guarantee.
 */
class TimerRepositoryTest {

    private val dao = FakeTimerDao()
    private val elapsed = FakeElapsedRealtimeClock(1_000.seconds)
    private val wallClock = FakeWallClock(T0)
    private val repository = TimerRepositoryImpl(dao, elapsed, wallClock)

    private suspend fun startedTimer(): Long {
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))
        repository.start(id)
        return id
    }

    @Test
    fun `a new timer is idle with no anchors and the next sort order`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))

        val timer = repository.find(id)!!

        assertThat(timer.state).isEqualTo(TimerState.IDLE)
        assertThat(timer.remaining).isEqualTo(5.minutes)
        assertThat(
            listOf(timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).containsExactly(null, null, null)
        assertThat(timer.sortOrder).isEqualTo(0)
        assertThat(listOf(timer.createdAt, timer.updatedAt)).containsExactly(T0, T0)
    }

    @Test
    fun `sort order continues from the highest existing`() = runTest {
        repository.create(TimerDraft(1.minutes))
        repository.create(TimerDraft(2.minutes))

        val id = repository.create(TimerDraft(3.minutes))

        assertThat(repository.find(id)!!.sortOrder).isEqualTo(2)
    }

    @Test
    fun `starting an idle timer sets all three anchors`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))

        repository.start(id)

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.RUNNING)
        assertThat(timer.startedAtElapsedRealtime).isEqualTo(1_000.seconds)
        assertThat(timer.endsAtElapsedRealtime).isEqualTo(1_300.seconds)
        assertThat(timer.endsAtWallClock).isEqualTo(T0 + 5.minutes)
    }

    @Test
    fun `pausing banks the monotonic remainder and clears every anchor`() = runTest {
        val id = startedTimer()

        elapsed.value = 1_100.seconds
        repository.pause(id)

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.PAUSED)
        assertThat(timer.remaining).isEqualTo(200.seconds)
        assertThat(
            listOf(timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).containsExactly(null, null, null)
    }

    @Test
    fun `resuming re-anchors from the banked remainder`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_100.seconds
        repository.pause(id)

        elapsed.value = 5_000.seconds
        repository.start(id)

        val timer = repository.find(id)!!
        assertThat(timer.startedAtElapsedRealtime).isEqualTo(5_000.seconds)
        assertThat(timer.endsAtElapsedRealtime).isEqualTo(5_200.seconds)
    }

    @Test
    fun `changing the system clock does not warp a running timer`() = runTest {
        startedTimer()
        val storedBefore = dao.stored.single()

        elapsed.value = 1_100.seconds
        wallClock.advance(3.hours)

        val forward = repository.timers().first().single()
        assertThat(forward.snapshotAt(elapsed.elapsedRealtime(), wallClock.now()).remaining)
            .isEqualTo(200.seconds)
        assertThat(dao.stored.single()).isEqualTo(storedBefore)

        wallClock.advance(-6.hours)

        val backward = repository.timers().first().single()
        assertThat(backward.snapshotAt(elapsed.elapsedRealtime(), wallClock.now()).remaining)
            .isEqualTo(200.seconds)
        assertThat(dao.stored.single()).isEqualTo(storedBefore)
    }

    @Test
    fun `starting an already-running timer changes nothing`() = runTest {
        val id = startedTimer()
        val storedBefore = dao.stored.single()

        elapsed.advance(30.seconds)
        repository.start(id)

        assertThat(dao.stored.single()).isEqualTo(storedBefore)
    }

    @Test
    fun `resetting returns the timer to its configured duration`() = runTest {
        val id = startedTimer()
        repository.addTime(id, 1.minutes)

        repository.reset(id)

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.IDLE)
        assertThat(timer.remaining).isEqualTo(5.minutes)
        assertThat(timer.duration).isEqualTo(5.minutes)
        assertThat(
            listOf(timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).containsExactly(null, null, null)
    }

    @Test
    fun `adding time to a running timer moves both end anchors and not the duration`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_100.seconds

        repository.addTime(id, 1.minutes)

        val timer = repository.find(id)!!
        assertThat(timer.endsAtElapsedRealtime).isEqualTo(1_360.seconds)
        // Both end anchors are rebased on what is left, each from its own clock
        // read at the moment of the edit. The fake wall clock has not moved
        // while the fake monotonic clock advanced 100 s — a divergence only a
        // test can produce — so the fallback lands 260 s after T0.
        assertThat(timer.endsAtWallClock).isEqualTo(T0 + 260.seconds)
        assertThat(timer.duration).isEqualTo(5.minutes)
        assertThat(timer.snapshotAt(1_100.seconds, T0).remaining).isEqualTo(260.seconds)
    }

    @Test
    fun `subtracting a minute rebases a running timer and preserves its configured duration`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_100.seconds

        repository.addTime(id, -1.minutes)

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.RUNNING)
        assertThat(timer.snapshotAt(1_100.seconds, T0).remaining).isEqualTo(140.seconds)
        assertThat(timer.endsAtElapsedRealtime).isEqualTo(1_240.seconds)
        assertThat(timer.duration).isEqualTo(5.minutes)
    }

    @Test
    fun `subtracting at or below a minute leaves the timer unchanged`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_250.seconds
        val before = dao.stored.single()

        repository.addTime(id, -1.minutes)

        assertThat(dao.stored.single()).isEqualTo(before)
    }

    @Test
    fun `subtracting from paused timer keeps it paused`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_100.seconds
        repository.pause(id)

        repository.addTime(id, -1.minutes)

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.PAUSED)
        assertThat(timer.remaining).isEqualTo(140.seconds)
    }

    @Test
    fun `adding time to a running timer whose end anchor has passed grants the whole extra`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_400.seconds // 100 s past the 1_300 s end anchor

        repository.addTime(id, 1.minutes)

        val timer = repository.find(id)!!
        assertThat(timer.remaining).isEqualTo(1.minutes)
        assertThat(timer.endsAtElapsedRealtime).isEqualTo(1_460.seconds)
        assertThat(timer.endsAtWallClock).isEqualTo(T0 + 1.minutes)
        assertThat(timer.snapshotAt(1_400.seconds, T0).remaining).isEqualTo(1.minutes)
    }

    @Test
    fun `every read-modify-write goes through the DAO transaction`() = runTest {
        val dao = TransactionSpyTimerDao()
        val repository = TimerRepositoryImpl(dao, elapsed, wallClock)
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))

        repository.start(id)
        elapsed.advance(30.seconds)
        repository.addTime(id, 1.minutes)
        repository.pause(id)
        repository.rename(id, "Risotto")
        repository.markExpired(id)
        repository.reset(id)

        assertThat(dao.updatesOutsideATransaction).isEqualTo(0)
    }

    /** Counts every `update` the repository makes without an open transaction. */
    private class TransactionSpyTimerDao : FakeTimerDao() {
        private var depth = 0
        var updatesOutsideATransaction = 0
            private set

        override suspend fun updateWithin(id: Long, transform: (TimerEntity) -> TimerEntity?) {
            depth++
            try {
                super.updateWithin(id, transform)
            } finally {
                depth--
            }
        }

        override suspend fun update(timer: TimerEntity) {
            if (depth == 0) updatesOutsideATransaction++
            super.update(timer)
        }
    }

    @Test
    fun `adding time to a paused timer extends the remainder only`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_100.seconds
        repository.pause(id)

        repository.addTime(id, 1.minutes)

        val timer = repository.find(id)!!
        assertThat(timer.remaining).isEqualTo(260.seconds)
        assertThat(timer.duration).isEqualTo(5.minutes)
    }

    @Test
    fun `marking a timer expired zeroes it and keeps its anchors as when it ended`() = runTest {
        val id = startedTimer()
        val running = repository.find(id)!!

        repository.markExpired(id)

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.EXPIRED)
        assertThat(timer.remaining).isEqualTo(Duration.ZERO)
        assertThat(
            listOf(timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).containsExactly(running.startedAtElapsedRealtime, running.endsAtElapsedRealtime, T0 + 5.minutes)
    }

    @Test
    fun `the repair drops a finished timer's last-boot anchors and keeps its wall-clock end`() = runTest {
        val id = startedTimer()
        repository.markExpired(id)
        elapsed.reboot(50.seconds)

        repository.repairAfterReboot()

        val timer = repository.find(id)!!
        assertThat(
            listOf(timer.state, timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).containsExactly(TimerState.EXPIRED, null, null, T0 + 5.minutes)
    }

    @Test
    fun `starting an expired timer restarts it from the full duration`() = runTest {
        val id = startedTimer()
        repository.markExpired(id)

        elapsed.value = 2_000.seconds
        repository.start(id)

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.RUNNING)
        assertThat(timer.endsAtElapsedRealtime).isEqualTo(2_300.seconds)
        assertThat(timer.remaining).isEqualTo(5.minutes)
    }

    @Test
    fun `reordering rewrites sort order in the given order`() = runTest {
        val a = repository.create(TimerDraft(1.minutes, "a"))
        val b = repository.create(TimerDraft(2.minutes, "b"))
        val c = repository.create(TimerDraft(3.minutes, "c"))

        repository.reorder(listOf(c, a, b))

        val timers = repository.timers().first()
        assertThat(timers.map { it.id }).containsExactly(c, a, b).inOrder()
        assertThat(timers.map { it.sortOrder }).containsExactly(0, 1, 2).inOrder()
    }

    @Test
    fun `reordering tolerates an unknown id`() = runTest {
        val a = repository.create(TimerDraft(1.minutes, "a"))
        val b = repository.create(TimerDraft(2.minutes, "b"))
        val c = repository.create(TimerDraft(3.minutes, "c"))

        repository.reorder(listOf(c, 999L, a, b))

        assertThat(repository.timers().first().map { it.id }).containsExactly(c, a, b).inOrder()
    }

    @Test
    fun `writes to a missing id are silent no-ops`() = runTest {
        startedTimer()
        val before = repository.timers().first()

        repository.start(999L)
        repository.pause(999L)
        repository.reset(999L)
        repository.addTime(999L, 1.minutes)
        repository.markExpired(999L)
        repository.rename(999L, "x")
        repository.delete(999L)

        assertThat(repository.timers().first()).isEqualTo(before)
        assertThat(repository.find(999L)).isNull()
    }

    // --- M3: the post-reboot repair ---

    @Test
    fun `the repair re-anchors a running timer from its wall-clock fallback`() = runTest {
        val id = startedTimer()
        elapsed.reboot(50.seconds)
        wallClock.advance(2.minutes)

        repository.repairAfterReboot()

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.RUNNING)
        assertThat(timer.remaining).isEqualTo(3.minutes)
        assertThat(timer.endsAtElapsedRealtime).isEqualTo(50.seconds + 3.minutes)
        assertThat(timer.startedAtElapsedRealtime).isEqualTo(50.seconds)
        assertThat(timer.endsAtWallClock).isEqualTo(T0 + 5.minutes)
    }

    @Test
    fun `a running timer whose wall-clock end has passed is expired by the repair`() = runTest {
        val id = startedTimer()
        elapsed.reboot(50.seconds)
        wallClock.advance(10.minutes)

        repository.repairAfterReboot()

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.EXPIRED)
        assertThat(timer.remaining).isEqualTo(Duration.ZERO)
        assertThat(
            listOf(timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).containsExactly(null, null, T0 + 5.minutes)
    }

    @Test
    fun `the repair leaves every timer that was not running exactly as it was`() = runTest {
        val paused = repository.create(TimerDraft(5.minutes, "paused"))
        repository.start(paused)
        elapsed.value = 1_100.seconds
        repository.pause(paused)
        repository.create(TimerDraft(3.minutes, "idle"))
        val expired = repository.create(TimerDraft(1.minutes, "expired"))
        repository.markExpired(expired)
        elapsed.reboot(50.seconds)
        wallClock.advance(2.minutes)
        val before = dao.stored

        repository.repairAfterReboot()

        assertThat(dao.stored).isEqualTo(before)
    }

    @Test
    fun `a running timer with no wall-clock fallback is paused at what it banked`() = runTest {
        val id = startedTimer()
        dao.update(dao.findById(id)!!.copy(endsAtWallClockMillis = null))
        elapsed.reboot(50.seconds)

        repository.repairAfterReboot()

        val timer = repository.find(id)!!
        assertThat(timer.state).isEqualTo(TimerState.PAUSED)
        assertThat(timer.remaining).isAtLeast(Duration.ZERO)
        assertThat(timer.remaining).isEqualTo(5.minutes)
    }

    @Test
    fun `the repair closes the blind spot a reboot opens under a running timer`() = runTest {
        val id = repository.create(TimerDraft(2.hours, "Roast"))
        repository.start(id)

        // A new boot whose uptime has already climbed past the stored start anchor,
        // and half an hour of wall-clock time gone with it.
        elapsed.reboot(5_000.seconds)
        wallClock.advance(30.minutes)

        val beforeRepair = repository.find(id)!!.snapshotAt(elapsed.elapsedRealtime(), wallClock.now())
        assertThat(beforeRepair.isRunning).isTrue()
        assertThat(beforeRepair.anchorIsStale).isFalse()
        assertThat(beforeRepair.remaining).isNotEqualTo(90.minutes)

        repository.repairAfterReboot()

        val repaired = repository.find(id)!!.snapshotAt(elapsed.elapsedRealtime(), wallClock.now())
        assertThat(repaired.remaining - 90.minutes).isLessThan(1.seconds)
        assertThat(90.minutes - repaired.remaining).isLessThan(1.seconds)
    }

    // --- M6: "+1 min" on an expired timer, and the two named edits (§5.9, D3/D12) ---

    /** §5.9 #1 */
    @Test
    fun `adding time to an expired timer resumes it with exactly the extra`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_400.seconds
        repository.markExpired(id)

        elapsed.value = 2_000.seconds
        repository.addTime(id, 1.minutes)

        val timer = repository.find(id)!!
        assertThat(
            listOf(
                timer.state,
                timer.remaining,
                timer.startedAtElapsedRealtime,
                timer.endsAtElapsedRealtime,
                timer.endsAtWallClock,
            ),
        ).containsExactly(
            TimerState.RUNNING,
            1.minutes,
            2_000.seconds,
            2_060.seconds,
            T0 + 1.minutes,
        ).inOrder()
    }

    /** §5.9 #2 */
    @Test
    fun `adding time to an expired timer leaves its configured duration alone`() = runTest {
        val id = startedTimer()
        repository.markExpired(id)

        repository.addTime(id, 1.minutes)

        assertThat(repository.find(id)!!.duration).isEqualTo(5.minutes)
    }

    /** §5.9 #3 */
    @Test
    fun `setting an idle timer's duration moves its remaining with it`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))

        repository.setDuration(id, 90.seconds)

        val timer = repository.find(id)!!
        assertThat(listOf(timer.duration, timer.remaining)).containsExactly(90.seconds, 90.seconds)
        assertThat(
            listOf(timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).containsExactly(null, null, null)
    }

    /** §5.9 #4 */
    @Test
    fun `a running timer's duration is not the caller's to change`() = runTest {
        startedTimer()
        val before = dao.stored.single()

        repository.setDuration(before.id, 90.seconds)

        assertThat(dao.stored.single()).isEqualTo(before)
    }

    /** §5.9 #5 */
    @Test
    fun `a paused timer's duration is not the caller's to change either`() = runTest {
        val id = startedTimer()
        elapsed.value = 1_100.seconds
        repository.pause(id)
        val before = dao.stored.single()

        repository.setDuration(id, 90.seconds)

        assertThat(dao.stored.single()).isEqualTo(before)
    }

    /** §5.9 #6 */
    @Test
    fun `a negative duration is stored as zero, never as a negative`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))

        repository.setDuration(id, -5.seconds)

        assertThat(repository.find(id)!!.duration).isEqualTo(Duration.ZERO)
    }

    /** §5.9 #7 */
    @Test
    fun `a ringtone is trimmed, and a blank one is absence`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))

        repository.setRingtoneUri(id, "  content://x  ")
        val trimmed = repository.find(id)!!.ringtoneUri
        repository.setRingtoneUri(id, "   ")

        assertThat(trimmed to repository.find(id)!!.ringtoneUri).isEqualTo("content://x" to null)
    }

    /** §5.9 #8 */
    @Test
    fun `both new edits touch no anchor and go through the DAO transaction`() = runTest {
        val spy = TransactionSpyTimerDao()
        val repository = TimerRepositoryImpl(spy, elapsed, wallClock)
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))
        repository.start(id)
        val anchors = repository.find(id)!!.let {
            listOf(it.startedAtElapsedRealtime, it.endsAtElapsedRealtime, it.endsAtWallClock)
        }

        repository.setRingtoneUri(id, "content://x")
        repository.setDuration(id, 90.seconds)

        val timer = repository.find(id)!!
        assertThat(
            listOf(timer.startedAtElapsedRealtime, timer.endsAtElapsedRealtime, timer.endsAtWallClock),
        ).isEqualTo(anchors)
        assertThat(spy.updatesOutsideATransaction).isEqualTo(0)
    }

    /** §5.9 #9 — added with the review fix for finding 1. */
    @Test
    fun `re-anchoring writes nothing when the wall clock has not moved`() = runTest {
        val id = startedTimer()
        val before = repository.find(id)!!

        repository.reanchorWallClocks()

        assertThat(repository.find(id)).isEqualTo(before)
    }

    /** §5.9 #10 — added with the review fix for finding 1. */
    @Test
    fun `re-anchoring leaves a paused timer alone`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta"))
        repository.start(id)
        repository.pause(id)
        val before = repository.find(id)!!

        wallClock.advance(1.hours)
        repository.reanchorWallClocks()

        assertThat(repository.find(id)).isEqualTo(before)
    }

    @Test
    fun `a transient draft is stored and read back as transient`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta", deleteAfterUse = true))

        assertThat(repository.find(id)!!.deleteAfterUse).isTrue()
    }

    @Test
    fun `resetting a transient timer returns it to idle without deleting it`() = runTest {
        val id = repository.create(TimerDraft(5.minutes, "Pasta", deleteAfterUse = true))
        repository.start(id)
        repository.markExpired(id)

        repository.reset(id)

        val timer = repository.find(id)
        assertThat(timer).isNotNull()
        assertThat(timer!!.state).isEqualTo(TimerState.IDLE)
    }
}
