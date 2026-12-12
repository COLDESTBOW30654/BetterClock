package de.jeanlucmakiola.clockula.domain.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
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
 * §5.1 — 16 cases. The app's **one** timer precedence, extracted from M4's pill
 * so the pill, the notification and the ring cannot disagree (D7). A row stored
 * RUNNING that has reached zero *reads* EXPIRED: conflating the stored state
 * with the read mode is how a readout starts lying.
 */
class TimerReadingsTest {

    private val now: Duration = 1_000.seconds
    private val wall: Instant = T0

    private fun read(
        timer: Timer,
        elapsedRealtime: Duration = now,
        wallClock: Instant = wall,
    ): TimerReading = TimerReadings.of(timer, elapsedRealtime, wallClock)

    private fun active(
        timers: List<Timer>,
        elapsedRealtime: Duration = now,
        wallClock: Instant = wall,
    ): List<TimerReading> = TimerReadings.active(timers, elapsedRealtime, wallClock)

    /** §5.1 #1 */
    @Test
    fun `an idle timer reads idle at its configured remaining`() {
        val timer = idleTimer(duration = 5.minutes)

        val reading = read(timer)

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.IDLE to 5.minutes)
    }

    /** §5.1 #2 */
    @Test
    fun `a running timer reads running at what its end anchor leaves`() {
        val timer = runningTimerWith(left = 100.seconds, elapsedNow = now, wallNow = wall)

        val reading = read(timer)

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.RUNNING to 100.seconds)
    }

    /** §5.1 #3 */
    @Test
    fun `a running timer exactly at its end anchor reads expired`() {
        val timer = runningTimerWith(left = 100.seconds, elapsedNow = now - 100.seconds, wallNow = wall)

        val reading = read(timer)

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.EXPIRED to Duration.ZERO)
    }

    /** §5.1 #4 */
    @Test
    fun `a running timer past its end anchor reads zero and never a negative`() {
        val timer = runningTimerWith(left = 100.seconds, elapsedNow = now - 200.seconds, wallNow = wall)

        val reading = read(timer)

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.EXPIRED to Duration.ZERO)
    }

    /** §5.1 #5 */
    @Test
    fun `a stored expired timer reads expired at zero`() {
        val reading = read(expiredTimer())

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.EXPIRED to Duration.ZERO)
    }

    /** §5.1 #6 */
    @Test
    fun `a paused timer keeps its banked remainder whatever either clock does`() {
        val timer = pausedTimer(remaining = 90.seconds)

        val reading = read(timer, elapsedRealtime = 9_999.seconds, wallClock = wall + 3.hours)

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.PAUSED to 90.seconds)
    }

    /** §5.1 #7 */
    @Test
    fun `a running timer anchored in a previous boot reads from its wall-clock fallback`() {
        val timer = timerAt(
            state = TimerState.RUNNING,
            remaining = 5.minutes,
            startedAtElapsedRealtime = now + 1.hours,
            endsAtElapsedRealtime = now + 1.hours + 5.minutes,
            endsAtWallClock = wall + 42.seconds,
        )

        val reading = read(timer)

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.RUNNING to 42.seconds)
    }

    /** §5.1 #8 */
    @Test
    fun `a running row with no end anchor reads paused at what it banked`() {
        val timer = timerAt(
            state = TimerState.RUNNING,
            remaining = 45.seconds,
            startedAtElapsedRealtime = now,
            endsAtElapsedRealtime = null,
            endsAtWallClock = null,
        )

        val reading = read(timer)

        assertThat(reading.mode to reading.remaining).isEqualTo(TimerMode.PAUSED to 45.seconds)
    }

    /** §5.1 #9 */
    @Test
    fun `an idle timer is not active`() {
        val readings = active(
            listOf(
                idleTimer(id = 1L),
                runningTimerWith(id = 2L, left = 1.minutes, elapsedNow = now),
                pausedTimer(id = 3L),
            ),
        )

        assertThat(readings.map { it.timer.id }).containsExactly(2L, 3L).inOrder()
    }

    /** §5.1 #10 */
    @Test
    fun `expiry outranks running, which outranks paused`() {
        val readings = active(
            listOf(
                pausedTimer(id = 1L),
                runningTimerWith(id = 2L, left = 1.minutes, elapsedNow = now),
                expiredTimer(id = 3L),
            ),
        )

        assertThat(readings.map { it.mode })
            .containsExactly(TimerMode.EXPIRED, TimerMode.RUNNING, TimerMode.PAUSED)
            .inOrder()
    }

    /** §5.1 #11 */
    @Test
    fun `the running timer with the least left comes first`() {
        val readings = active(
            listOf(
                runningTimerWith(id = 1L, left = 90.seconds, elapsedNow = now),
                runningTimerWith(id = 2L, left = 30.seconds, elapsedNow = now),
            ),
        )

        assertThat(readings.map { it.timer.id }).containsExactly(2L, 1L).inOrder()
    }

    /** §5.1 #12 */
    @Test
    fun `two expired timers tie on the lower sort order`() {
        val readings = active(
            listOf(expiredTimer(id = 1L, sortOrder = 5), expiredTimer(id = 2L, sortOrder = 2)),
        )

        assertThat(readings.map { it.timer.id }).containsExactly(2L, 1L).inOrder()
    }

    /** §5.1 #13 */
    @Test
    fun `an equal sort order ties on the lower id`() {
        val readings = active(
            listOf(expiredTimer(id = 9L, sortOrder = 3), expiredTimer(id = 4L, sortOrder = 3)),
        )

        assertThat(readings.map { it.timer.id }).containsExactly(4L, 9L).inOrder()
    }

    /** §5.1 #14 */
    @Test
    fun `nothing active has no subject`() {
        assertThat(TimerReadings.subject(active(emptyList()))).isNull()
    }

    /** §5.1 #15 */
    @Test
    fun `the subject is the first active reading`() {
        val readings = active(
            listOf(
                pausedTimer(id = 1L),
                runningTimerWith(id = 2L, left = 1.minutes, elapsedNow = now),
                expiredTimer(id = 3L),
                idleTimer(id = 4L),
            ),
        )

        assertThat(TimerReadings.subject(readings)).isEqualTo(readings.first())
    }

    /** §5.1 #16 */
    @Test
    fun `moving the system clock three hours either way moves no reading`() {
        val timers = listOf(
            runningTimerWith(id = 1L, left = 90.seconds, elapsedNow = now, wallNow = wall),
            pausedTimer(id = 2L, remaining = 30.seconds),
        )
        val before = active(timers)

        val forward = active(timers, wallClock = wall + 3.hours)
        val backward = active(timers, wallClock = wall - 3.hours)

        assertThat(listOf(forward, backward)).containsExactly(before, before)
    }

    // --- #41: how long ago a timer finished ---

    @Test
    fun `a running row past its end has run over by what its elapsed anchor says`() {
        val timer = runningTimerWith(left = 100.seconds, elapsedNow = now - 142.seconds, wallNow = wall)

        val reading = read(timer)

        assertThat(TimerReadings.overtime(reading, now, wall)).isEqualTo(42.seconds)
    }

    @Test
    fun `an expired row has run over since the wall-clock end it kept`() {
        val reading = read(expiredTimer().copy(endsAtWallClock = wall - 3.minutes))

        assertThat(TimerReadings.overtime(reading, now, wall)).isEqualTo(3.minutes)
    }

    @Test
    fun `an expired row with this boot's anchors ignores a change of the wall clock`() {
        val ended = runningTimerWith(left = 100.seconds, elapsedNow = now - 130.seconds, wallNow = wall)
        val reading = read(ended.copy(state = TimerState.EXPIRED, remaining = Duration.ZERO))

        // The clock was moved back ten minutes since: the count-up does not care.
        assertThat(TimerReadings.overtime(reading, now, wall - 10.minutes)).isEqualTo(30.seconds)
    }

    @Test
    fun `an expired row that kept no end has no overtime to show`() {
        assertThat(TimerReadings.overtime(read(expiredTimer()), now, wall)).isNull()
    }

    @Test
    fun `a timer still counting has no overtime`() {
        val reading = read(runningTimerWith(left = 100.seconds, elapsedNow = now, wallNow = wall))

        assertThat(TimerReadings.overtime(reading, now, wall)).isNull()
    }
}
