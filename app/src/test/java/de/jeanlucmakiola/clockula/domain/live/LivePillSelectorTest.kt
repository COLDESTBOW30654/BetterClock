package de.jeanlucmakiola.clockula.domain.live

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchReadings
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.runningTimer
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The pill's whole decision: which of a drawer full of timers and a stopwatch
 * the user actually needs to see, in which mode, and at what value. It reads
 * through the snapshots, so a running timer that has reached zero flips to
 * EXPIRED before the expiry write lands.
 */
class LivePillSelectorTest {

    private val now: Duration = 1.hours
    private val wall: Instant = instantAt(BERLIN, "2026-06-10T12:00")

    private val idleStopwatch = StopwatchRun()

    private fun running(
        id: Long = 7L,
        label: String = "Pasta",
        left: Duration,
        sortOrder: Int = 0,
        elapsedNow: Duration = now,
    ): Timer = runningTimer().copy(
        id = id,
        label = label,
        state = TimerState.RUNNING,
        remaining = left,
        startedAtElapsedRealtime = Duration.ZERO,
        endsAtElapsedRealtime = elapsedNow + left,
        endsAtWallClock = wall + left,
        sortOrder = sortOrder,
    )

    private fun paused(id: Long = 7L, remaining: Duration, sortOrder: Int = 0): Timer =
        runningTimer().copy(
            id = id,
            state = TimerState.PAUSED,
            remaining = remaining,
            startedAtElapsedRealtime = null,
            endsAtElapsedRealtime = null,
            endsAtWallClock = null,
            sortOrder = sortOrder,
        )

    private fun expired(id: Long = 7L, sortOrder: Int = 0): Timer = runningTimer().copy(
        id = id,
        state = TimerState.EXPIRED,
        remaining = Duration.ZERO,
        startedAtElapsedRealtime = null,
        endsAtElapsedRealtime = null,
        endsAtWallClock = null,
        sortOrder = sortOrder,
    )

    private fun idle(id: Long = 7L): Timer = runningTimer().copy(
        id = id,
        state = TimerState.IDLE,
        remaining = 5.minutes,
        startedAtElapsedRealtime = null,
        endsAtElapsedRealtime = null,
        endsAtWallClock = null,
    )

    private fun stopwatch(
        state: StopwatchState,
        accumulated: Duration = Duration.ZERO,
        startedAt: Duration? = null,
    ) = StopwatchRun(state = state, accumulated = accumulated, startedAtElapsedRealtime = startedAt)

    private fun select(
        timers: List<Timer>,
        run: StopwatchRun = idleStopwatch,
        elapsedRealtime: Duration = now,
        wallClock: Instant = wall,
    ) = LivePillSelector.select(timers, run, elapsedRealtime, wallClock)

    @Test
    fun `nothing active shows no pill`() {
        assertThat(select(emptyList())).isNull()
    }

    @Test
    fun `idle timers and an idle stopwatch show no pill`() {
        val timers = listOf(idle(1L), idle(2L), idle(3L))

        assertThat(select(timers)).isNull()
    }

    @Test
    fun `a single running timer is the subject, at its remaining time`() {
        val timers = listOf(running(id = 7L, label = "Pasta", left = 4.minutes))

        val state = select(timers)

        assertThat(state).isEqualTo(
            LivePillState(
                subject = LivePillSubject.TimerSubject(7L, "Pasta"),
                mode = LivePillMode.RUNNING,
                value = 4.minutes,
                otherActiveTimers = 0,
            ),
        )
    }

    @Test
    fun `the value follows the monotonic clock without a repository write`() {
        val timers = listOf(running(left = 4.minutes))

        val state = select(timers, elapsedRealtime = now + 60.seconds)

        assertThat(state?.value).isEqualTo(3.minutes)
    }

    @Test
    fun `changing the system time cannot warp a running timer`() {
        val timers = listOf(running(left = 4.minutes))

        val values = listOf(wall, wall + 3.hours, wall - 3.hours)
            .map { select(timers, wallClock = it)?.value }

        assertThat(values).containsExactly(4.minutes, 4.minutes, 4.minutes)
    }

    @Test
    fun `the running timer with the least left wins, and the other is counted`() {
        val timers = listOf(
            running(id = 1L, label = "Long", left = 9.minutes),
            running(id = 2L, label = "Short", left = 2.minutes),
        )

        val state = select(timers)

        assertThat(state).isEqualTo(
            LivePillState(
                subject = LivePillSubject.TimerSubject(2L, "Short"),
                mode = LivePillMode.RUNNING,
                value = 2.minutes,
                otherActiveTimers = 1,
            ),
        )
    }

    @Test
    fun `a tie on remaining breaks on sort order`() {
        val timers = listOf(
            running(id = 1L, label = "Second", left = 2.minutes, sortOrder = 1),
            running(id = 2L, label = "First", left = 2.minutes, sortOrder = 0),
        )

        assertThat(select(timers)?.subject).isEqualTo(LivePillSubject.TimerSubject(2L, "First"))
    }

    @Test
    fun `a tie on sort order breaks on the lower id`() {
        val timers = listOf(
            running(id = 9L, label = "Nine", left = 2.minutes, sortOrder = 0),
            running(id = 4L, label = "Four", left = 2.minutes, sortOrder = 0),
        )

        assertThat(select(timers)?.subject).isEqualTo(LivePillSubject.TimerSubject(4L, "Four"))
    }

    @Test
    fun `an expired timer outranks a running one`() {
        val timers = listOf(
            running(id = 1L, label = "Nearly", left = 1.seconds),
            expired(id = 2L),
        )

        val state = select(timers)

        assertThat(state?.let { it.subject to it.mode to it.value }).isEqualTo(
            (LivePillSubject.TimerSubject(2L, "Pasta") to LivePillMode.EXPIRED) to Duration.ZERO,
        )
    }

    @Test
    fun `a running timer that has reached zero reads as expired before the write lands`() {
        val timers = listOf(running(id = 7L, left = Duration.ZERO))

        val state = select(timers)

        assertThat(state?.mode to state?.value).isEqualTo(LivePillMode.EXPIRED to Duration.ZERO)
    }

    @Test
    fun `expired timers break their own tie on sort order`() {
        val timers = listOf(
            expired(id = 1L, sortOrder = 3),
            expired(id = 2L, sortOrder = 1),
            running(id = 3L, left = 5.minutes),
        )

        val state = select(timers)

        assertThat(state?.subject to state?.otherActiveTimers)
            .isEqualTo(LivePillSubject.TimerSubject(2L, "Pasta") to 2)
    }

    @Test
    fun `with only paused timers the lowest sort order is the subject`() {
        val timers = listOf(
            paused(id = 1L, remaining = 30.seconds, sortOrder = 2),
            paused(id = 2L, remaining = 90.seconds, sortOrder = 0),
        )

        val state = select(timers)

        assertThat(state?.let { Triple(it.subject, it.mode, it.value) }).isEqualTo(
            Triple(LivePillSubject.TimerSubject(2L, "Pasta"), LivePillMode.PAUSED, 90.seconds),
        )
    }

    @Test
    fun `a running timer outranks a paused one`() {
        val timers = listOf(paused(id = 1L, remaining = 30.seconds), running(id = 2L, left = 9.minutes))

        assertThat(select(timers)?.mode).isEqualTo(LivePillMode.RUNNING)
    }

    @Test
    fun `an expired timer outranks a paused one`() {
        val timers = listOf(paused(id = 1L, remaining = 30.seconds), expired(id = 2L))

        assertThat(select(timers)?.mode).isEqualTo(LivePillMode.EXPIRED)
    }

    @Test
    fun `any active timer outranks the stopwatch`() {
        val timers = listOf(paused(id = 1L, remaining = 30.seconds))
        val run = stopwatch(StopwatchState.RUNNING, startedAt = now - 90.seconds)

        assertThat(select(timers, run)?.subject)
            .isEqualTo(LivePillSubject.TimerSubject(1L, "Pasta"))
    }

    @Test
    fun `a running stopwatch is the subject when no timer is active`() {
        val run = stopwatch(StopwatchState.RUNNING, startedAt = now - 90.seconds)

        val state = select(emptyList(), run)

        assertThat(state).isEqualTo(
            LivePillState(
                subject = LivePillSubject.StopwatchSubject,
                mode = LivePillMode.RUNNING,
                value = 90.seconds,
                otherActiveTimers = 0,
            ),
        )
    }

    @Test
    fun `a paused stopwatch shows what it banked`() {
        val run = stopwatch(StopwatchState.PAUSED, accumulated = 42.seconds)

        val state = select(emptyList(), run)

        assertThat(state?.let { Triple(it.subject, it.mode, it.value) }).isEqualTo(
            Triple(LivePillSubject.StopwatchSubject, LivePillMode.PAUSED, 42.seconds),
        )
    }

    @Test
    fun `idle timers do not keep the stopwatch off the pill`() {
        val run = stopwatch(StopwatchState.RUNNING, startedAt = now - 5.seconds)

        val state = select(listOf(idle(1L), idle(2L)), run)

        assertThat(state?.subject to state?.otherActiveTimers)
            .isEqualTo(LivePillSubject.StopwatchSubject to 0)
    }

    @Test
    fun `a stopwatch whose anchor survived a reboot reads as paused at what it banked`() {
        val run = stopwatch(
            StopwatchState.RUNNING,
            accumulated = 42.seconds,
            startedAt = now + 1.minutes,
        )

        val state = select(emptyList(), run)

        assertThat(state?.mode to state?.value).isEqualTo(LivePillMode.PAUSED to 42.seconds)
    }

    @Test
    fun `a stale anchor falls back to the wall-clock deadline`() {
        val timers = listOf(
            running(left = 4.minutes).copy(
                startedAtElapsedRealtime = now + 1.minutes,
                endsAtElapsedRealtime = now + 5.minutes,
                endsAtWallClock = wall + 10.minutes,
            ),
        )

        val state = select(timers)

        assertThat(state?.mode to state?.value).isEqualTo(LivePillMode.RUNNING to 10.minutes)
    }

    @Test
    fun `a stale anchor with no wall-clock fallback reads as expired`() {
        val timers = listOf(
            running(left = 4.minutes).copy(
                startedAtElapsedRealtime = now + 1.minutes,
                endsAtElapsedRealtime = now + 5.minutes,
                endsAtWallClock = null,
            ),
        )

        val state = select(timers)

        assertThat(state?.mode to state?.value).isEqualTo(LivePillMode.EXPIRED to Duration.ZERO)
    }

    @Test
    fun `a corrupt running row reads as paused at what it banked, without throwing`() {
        val timers = listOf(
            running(left = 4.minutes).copy(
                remaining = 5.minutes,
                startedAtElapsedRealtime = null,
                endsAtElapsedRealtime = null,
            ),
        )

        val state = select(timers)

        assertThat(state?.mode to state?.value).isEqualTo(LivePillMode.PAUSED to 5.minutes)
    }

    @Test
    fun `the other-timer count is never negative`() {
        val timers = listOf(running(left = 4.minutes))

        assertThat(select(timers)?.otherActiveTimers).isEqualTo(0)
    }

    @Test
    fun `idle timers are not counted as other active timers`() {
        val timers = listOf(running(id = 1L, left = 4.minutes)) + (2L..5L).map { idle(it) }

        assertThat(select(timers)?.otherActiveTimers).isEqualTo(0)
    }

    @Test
    fun `the stopwatch never reports other active timers`() {
        val run = stopwatch(StopwatchState.RUNNING, startedAt = now - 5.seconds)

        assertThat(select((1L..4L).map { idle(it) }, run)?.otherActiveTimers).isEqualTo(0)
    }

    @Test
    fun `only an expired pill refuses to be paused`() {
        val modes = LivePillMode.entries.associateWith { mode ->
            LivePillState(LivePillSubject.StopwatchSubject, mode, Duration.ZERO, 0).canPause
        }

        assertThat(modes).containsExactly(
            LivePillMode.RUNNING, true,
            LivePillMode.PAUSED, true,
            LivePillMode.EXPIRED, false,
        )
    }

    @Test
    fun `selecting twice over the same inputs gives the same answer`() {
        val timers = listOf(running(left = 4.minutes), paused(id = 8L, remaining = 30.seconds))

        val first = select(timers)
        val second = select(timers)

        assertThat(first).isEqualTo(second)
    }


    // --- M7 §5.10: the pill and the tab share one reading (D6) ---

    /** §5.10 #1 */
    @Test
    fun `the pill's stopwatch reading is StopwatchReadings' own`() {
        val runs = listOf(
            StopwatchRun(StopwatchState.RUNNING, 10.seconds, now - 30.seconds),
            StopwatchRun(StopwatchState.PAUSED, 42.seconds, null),
            StopwatchRun(StopwatchState.RUNNING, 25.seconds, now + 500.seconds),
            idleStopwatch,
        )

        val pills = runs.map { select(emptyList(), run = it) }

        val expected = runs.map { run ->
            val reading = StopwatchReadings.of(run, now)
            when (reading.mode) {
                StopwatchState.IDLE -> null
                StopwatchState.RUNNING -> LivePillMode.RUNNING to reading.elapsed
                StopwatchState.PAUSED -> LivePillMode.PAUSED to reading.elapsed
            }
        }
        assertThat(pills.map { it?.let { pill -> pill.mode to pill.value } }).isEqualTo(expected)
    }
}
