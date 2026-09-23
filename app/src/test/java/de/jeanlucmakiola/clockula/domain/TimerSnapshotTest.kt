package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.T0
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The wall-clock / elapsed-realtime distinction, resolved. A running timer
 * counts down on the monotonic clock and consults the wall clock only after a
 * reboot — docs/PLAN.md §5 calls this the single easiest thing to get wrong.
 */
class TimerSnapshotTest {

    private fun timer(
        state: TimerState = TimerState.RUNNING,
        remaining: Duration = 5.minutes,
        startedAtElapsedRealtime: Duration? = 1_000.seconds,
        endsAtElapsedRealtime: Duration? = 1_300.seconds,
        endsAtWallClock: Instant? = T0 + 300.seconds,
    ) = Timer(
        id = 1L,
        label = "Pasta",
        duration = 5.minutes,
        state = state,
        remaining = remaining,
        startedAtElapsedRealtime = startedAtElapsedRealtime,
        endsAtElapsedRealtime = endsAtElapsedRealtime,
        endsAtWallClock = endsAtWallClock,
        ringtoneUri = null,
        sortOrder = 0,
        createdAt = T0,
        updatedAt = T0,
        deleteAfterUse = false,
    )

    private fun idleTimer(state: TimerState, remaining: Duration) = timer(
        state = state,
        remaining = remaining,
        startedAtElapsedRealtime = null,
        endsAtElapsedRealtime = null,
        endsAtWallClock = null,
    )

    @Test
    fun `an idle timer reads its stored remaining time`() {
        val timer = idleTimer(TimerState.IDLE, 5.minutes)

        val snapshot = timer.snapshotAt(9_999.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(5.minutes, isRunning = false, hasExpired = false, anchorIsStale = false),
        )
    }

    @Test
    fun `a paused timer reads its stored remaining time`() {
        val timer = idleTimer(TimerState.PAUSED, 90.seconds)

        val snapshot = timer.snapshotAt(9_999.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(90.seconds, isRunning = false, hasExpired = false, anchorIsStale = false),
        )
    }

    @Test
    fun `an expired timer reads zero`() {
        val timer = idleTimer(TimerState.EXPIRED, 0.seconds)

        val snapshot = timer.snapshotAt(1.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(Duration.ZERO, isRunning = false, hasExpired = true, anchorIsStale = false),
        )
    }

    @Test
    fun `a running timer counts down on the monotonic clock`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(1_100.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(200.seconds, isRunning = true, hasExpired = false, anchorIsStale = false),
        )
    }

    @Test
    fun `moving the system clock forward does not warp a running timer`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(1_100.seconds, T0 + 3.hours)

        assertThat(snapshot).isEqualTo(timer.snapshotAt(1_100.seconds, T0))
        assertThat(snapshot.remaining).isEqualTo(200.seconds)
    }

    @Test
    fun `moving the system clock backward does not warp a running timer`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(1_100.seconds, T0 - 3.hours)

        assertThat(snapshot).isEqualTo(timer.snapshotAt(1_100.seconds, T0))
        assertThat(snapshot.remaining).isEqualTo(200.seconds)
    }

    @Test
    fun `exactly at its end instant a running timer has expired`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(1_300.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(Duration.ZERO, isRunning = false, hasExpired = true, anchorIsStale = false),
        )
    }

    @Test
    fun `past its end instant the remaining time clamps at zero`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(2_000.seconds, T0)

        assertThat(snapshot.remaining).isEqualTo(Duration.ZERO)
        assertThat(snapshot.remaining.isNegative()).isFalse()
        assertThat(snapshot.hasExpired).isTrue()
    }

    @Test
    fun `exactly at its start instant the anchor is not stale`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(1_000.seconds, T0)

        assertThat(snapshot.anchorIsStale).isFalse()
        assertThat(snapshot.remaining).isEqualTo(300.seconds)
    }

    @Test
    fun `after a reboot a running timer falls back to the wall clock`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(30.seconds, T0 + 100.seconds)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(200.seconds, isRunning = true, hasExpired = false, anchorIsStale = true),
        )
    }

    @Test
    fun `after a reboot past the wall-clock end the timer has expired`() {
        val timer = timer()

        val snapshot = timer.snapshotAt(30.seconds, T0 + 400.seconds)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(Duration.ZERO, isRunning = false, hasExpired = true, anchorIsStale = true),
        )
    }

    @Test
    fun `a stale anchor with no wall-clock fallback reads as expired`() {
        val timer = timer(endsAtWallClock = null)

        val snapshot = timer.snapshotAt(30.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(Duration.ZERO, isRunning = false, hasExpired = true, anchorIsStale = true),
        )
    }

    @Test
    fun `a running row with no end anchor degrades instead of throwing`() {
        val timer = timer(remaining = 42.seconds, endsAtElapsedRealtime = null)

        val snapshot = timer.snapshotAt(1_100.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(42.seconds, isRunning = false, hasExpired = false, anchorIsStale = true),
        )
    }

    @Test
    fun `a running row with no start anchor degrades instead of throwing`() {
        val timer = timer(remaining = 42.seconds, startedAtElapsedRealtime = null)

        val snapshot = timer.snapshotAt(1_100.seconds, T0)

        assertThat(snapshot).isEqualTo(
            TimerSnapshot(42.seconds, isRunning = false, hasExpired = false, anchorIsStale = true),
        )
    }
}
