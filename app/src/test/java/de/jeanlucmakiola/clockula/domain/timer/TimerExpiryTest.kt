package de.jeanlucmakiola.clockula.domain.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import de.jeanlucmakiola.clockula.testing.timerAt
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * §5.3 — 14 cases. One expiry slot for every timer, and the fire is an
 * idempotent sweep carrying no id (D5): a late fire expires everything that
 * came due, an early one writes nothing, and the anchors *are* the watermark.
 * Both answers come from the snapshot, never from the raw anchor.
 */
class TimerExpiryTest {

    private val now: Duration = 1_000.seconds
    private val wall: Instant = T0

    private fun due(
        timers: List<Timer>,
        elapsedRealtime: Duration = now,
        wallClock: Instant = wall,
    ): List<Long> = TimerExpiry.dueIds(timers, elapsedRealtime, wallClock)

    private fun deadline(
        timers: List<Timer>,
        elapsedRealtime: Duration = now,
        wallClock: Instant = wall,
    ): Duration? = TimerExpiry.nextDeadline(timers, elapsedRealtime, wallClock)

    /** §5.3 #1 */
    @Test
    fun `no timers is nothing due and no deadline`() {
        assertThat(due(emptyList()) to deadline(emptyList())).isEqualTo(emptyList<Long>() to null)
    }

    /** §5.3 #2 */
    @Test
    fun `a running timer with a minute left is not due and holds the slot`() {
        val timers = listOf(runningTimerWith(left = 60.seconds, elapsedNow = now))

        assertThat(due(timers) to deadline(timers)).isEqualTo(emptyList<Long>() to now + 60.seconds)
    }

    /** §5.3 #3 */
    @Test
    fun `a running timer exactly at zero is due`() {
        val timers = listOf(runningTimerWith(id = 7L, left = 60.seconds, elapsedNow = now - 60.seconds))

        assertThat(due(timers)).containsExactly(7L)
    }

    /** §5.3 #4 */
    @Test
    fun `a fire five minutes late still finds the timer due`() {
        val timers = listOf(runningTimerWith(id = 7L, left = 60.seconds, elapsedNow = now - 6.minutes))

        assertThat(due(timers)).containsExactly(7L)
    }

    /** §5.3 #5 */
    @Test
    fun `a paused timer with nothing left is not due because it is not counting`() {
        val timers = listOf(pausedTimer(id = 7L, remaining = Duration.ZERO))

        assertThat(due(timers)).isEmpty()
    }

    /** §5.3 #6 */
    @Test
    fun `an already-expired timer is neither due again nor a deadline`() {
        val timers = listOf(expiredTimer(id = 7L))

        assertThat(due(timers) to deadline(timers)).isEqualTo(emptyList<Long>() to null)
    }

    /** §5.3 #7 */
    @Test
    fun `the slot holds the earliest of two running deadlines`() {
        val timers = listOf(
            runningTimerWith(id = 1L, left = 200.seconds, elapsedNow = now),
            runningTimerWith(id = 2L, left = 60.seconds, elapsedNow = now),
        )

        assertThat(deadline(timers)).isEqualTo(now + 60.seconds)
    }

    /** §5.3 #8 */
    @Test
    fun `a timer anchored in a previous boot is registered from its wall-clock fallback`() {
        val timers = listOf(
            timerAt(
                state = TimerState.RUNNING,
                remaining = 5.minutes,
                startedAtElapsedRealtime = now + 1.hours,
                endsAtElapsedRealtime = now + 1.hours + 5.minutes,
                endsAtWallClock = wall + 30.seconds,
            ),
        )

        assertThat(deadline(timers)).isEqualTo(now + 30.seconds)
    }

    /** §5.3 #9 */
    @Test
    fun `a dead anchor whose wall-clock fallback has passed is due`() {
        val timers = listOf(
            timerAt(
                id = 7L,
                state = TimerState.RUNNING,
                remaining = 5.minutes,
                startedAtElapsedRealtime = now + 1.hours,
                endsAtElapsedRealtime = now + 1.hours + 5.minutes,
                endsAtWallClock = wall - 30.seconds,
            ),
        )

        assertThat(due(timers)).containsExactly(7L)
    }

    /** §5.3 #10 */
    @Test
    fun `a running row with no anchors and time banked is not due`() {
        val timers = listOf(
            timerAt(
                id = 7L,
                state = TimerState.RUNNING,
                remaining = 45.seconds,
                startedAtElapsedRealtime = null,
                endsAtElapsedRealtime = null,
                endsAtWallClock = null,
            ),
        )

        assertThat(due(timers) to deadline(timers)).isEqualTo(emptyList<Long>() to null)
    }

    /** §5.3 #11 */
    @Test
    fun `a running row with no anchors and nothing banked is due`() {
        val timers = listOf(
            timerAt(
                id = 7L,
                state = TimerState.RUNNING,
                remaining = Duration.ZERO,
                startedAtElapsedRealtime = null,
                endsAtElapsedRealtime = null,
                endsAtWallClock = null,
            ),
        )

        assertThat(due(timers)).containsExactly(7L)
    }

    /** §5.3 #12 */
    @Test
    fun `three due timers come back in subject order`() {
        val timers = listOf(
            runningTimerWith(id = 1L, left = 1.seconds, elapsedNow = now - 1.minutes, sortOrder = 2),
            runningTimerWith(id = 2L, left = 1.seconds, elapsedNow = now - 1.minutes, sortOrder = 0),
            runningTimerWith(id = 3L, left = 1.seconds, elapsedNow = now - 1.minutes, sortOrder = 1),
        )

        assertThat(due(timers)).containsExactly(2L, 3L, 1L).inOrder()
    }

    /** §5.3 #13 */
    @Test
    fun `three hours of clock jump forward leaves the deadline where it was`() {
        val timers = listOf(runningTimerWith(id = 7L, left = 60.seconds, elapsedNow = now))

        val jumped = wall + 3.hours

        assertThat(due(timers, wallClock = jumped) to deadline(timers, wallClock = jumped))
            .isEqualTo(emptyList<Long>() to now + 60.seconds)
    }

    /** §5.3 #14 */
    @Test
    fun `three hours of clock jump backward leaves the deadline where it was`() {
        val timers = listOf(runningTimerWith(id = 7L, left = 60.seconds, elapsedNow = now))

        assertThat(deadline(timers, wallClock = wall - 3.hours)).isEqualTo(now + 60.seconds)
    }
}
