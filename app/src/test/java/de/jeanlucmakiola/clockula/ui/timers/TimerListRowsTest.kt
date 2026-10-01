package de.jeanlucmakiola.clockula.ui.timers

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * §5.11 — 11 cases. The tab is a list in **storage order**, never in subject
 * order (D22): an expired timer does not jump to the top, because a row that
 * moves under a thumb is worse than a row the user has to look for.
 */
class TimerListRowsTest {

    private val now: Duration = 1_000.seconds
    private val wall: Instant = T0

    private fun rows(
        timers: List<Timer>,
        elapsedRealtime: Duration = now,
        wallClock: Instant = wall,
    ): List<TimerRowState> = TimerListRows.from(timers, elapsedRealtime, wallClock)

    /** §5.11 #1 */
    @Test
    fun `no timers is no rows`() {
        assertThat(rows(emptyList())).isEmpty()
    }

    /** §5.11 #2 */
    @Test
    fun `the rows come back in storage order`() {
        val result = rows(
            listOf(
                pausedTimer(id = 1L, sortOrder = 2),
                runningTimerWith(id = 2L, left = 1.minutes, elapsedNow = now, sortOrder = 0),
                idleTimer(id = 3L, sortOrder = 1),
            ),
        )

        assertThat(result.map { it.id }).containsExactly(2L, 3L, 1L).inOrder()
    }

    /** §5.11 #3 */
    @Test
    fun `an expired timer does not jump to the top`() {
        val result = rows(
            listOf(
                runningTimerWith(id = 1L, left = 1.minutes, elapsedNow = now, sortOrder = 0),
                expiredTimer(id = 2L, sortOrder = 2),
            ),
        )

        assertThat(result.map { it.id to it.mode })
            .containsExactly(1L to TimerMode.RUNNING, 2L to TimerMode.EXPIRED)
            .inOrder()
    }

    /** §5.11 #4 */
    @Test
    fun `an idle timer reads its configured length, empty progress`() {
        val row = rows(listOf(idleTimer(duration = 5.minutes))).single()

        assertThat(row.remaining to row.progress).isEqualTo(5.minutes to 0f)
    }

    /** §5.11 #5 */
    @Test
    fun `a running timer halfway through is half full`() {
        val timer = runningTimerWith(left = 150.seconds, elapsedNow = now, duration = 5.minutes)

        assertThat(rows(listOf(timer)).single().progress).isEqualTo(0.5f)
    }

    /** §5.11 #6 */
    @Test
    fun `a paused timer reads its banked remainder`() {
        val timer = pausedTimer(remaining = 60.seconds, duration = 5.minutes)

        val row = rows(listOf(timer)).single()

        assertThat(row.remaining to row.progress).isEqualTo(60.seconds to 0.8f)
    }

    /** §5.11 #7 */
    @Test
    fun `an expired timer reads full progress`() {
        val row = rows(listOf(expiredTimer(duration = 5.minutes))).single()

        assertThat(row.remaining to row.progress).isEqualTo(Duration.ZERO to 1f)
    }

    /** §5.11 #8 */
    @Test
    fun `a zero-length timer divides by nothing`() {
        val row = rows(listOf(idleTimer(duration = Duration.ZERO))).single()

        assertThat(row.progress).isEqualTo(0f)
    }

    /** §5.11 #9 */
    @Test
    fun `a timer with more left than its length is clamped empty`() {
        val timer = runningTimerWith(left = 10.minutes, elapsedNow = now, duration = 5.minutes)

        assertThat(rows(listOf(timer)).single().progress).isEqualTo(0f)
    }

    /** §5.11 #10 */
    @Test
    fun `a blank label stays blank, because the composable owns the fallback`() {
        val row = rows(listOf(idleTimer(label = ""))).single()

        assertThat(row.label).isEmpty()
    }

    /** §5.11 #11 */
    @Test
    fun `three hours of clock jump each way changes no readout`() {
        val timers = listOf(runningTimerWith(left = 150.seconds, elapsedNow = now, wallNow = wall))
        val before = rows(timers)

        val forward = rows(timers, wallClock = wall + 3.hours)
        val backward = rows(timers, wallClock = wall - 3.hours)

        assertThat(listOf(forward, backward)).containsExactly(before, before)
    }
}
