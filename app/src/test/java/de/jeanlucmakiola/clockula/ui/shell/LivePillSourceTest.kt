package de.jeanlucmakiola.clockula.ui.shell

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.live.LivePillMode
import de.jeanlucmakiola.clockula.domain.live.LivePillSubject
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.FakeStopwatchRepository
import de.jeanlucmakiola.clockula.testing.FakeTicker
import de.jeanlucmakiola.clockula.testing.FakeTimerRepository
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.runningTimer
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The pill's wiring: two repositories and one injected ticker, combined into a
 * single distinct-until-changed stream. A repository write lands at once; the
 * seconds ticking down cost nothing but a tick.
 */
class LivePillSourceTest {

    private val now = 1.hours
    private val wallInstant = instantAt(BERLIN, "2026-06-10T12:00")

    private val timers = FakeTimerRepository()
    private val stopwatch = FakeStopwatchRepository()
    private val elapsed = FakeElapsedRealtimeClock(now)
    private val wall = FakeWallClock(wallInstant)
    private val ticker = FakeTicker()

    private val source = LivePillSource(timers, stopwatch, elapsed, wall, ticker)

    private fun running(id: Long = 7L, label: String = "Pasta", left: Duration): Timer =
        runningTimer().copy(
            id = id,
            label = label,
            state = TimerState.RUNNING,
            remaining = left,
            startedAtElapsedRealtime = Duration.ZERO,
            endsAtElapsedRealtime = now + left,
            endsAtWallClock = wallInstant + left,
            sortOrder = 0,
        )

    private fun pausedForm(timer: Timer): Timer = timer.copy(
        state = TimerState.PAUSED,
        startedAtElapsedRealtime = null,
        endsAtElapsedRealtime = null,
        endsAtWallClock = null,
    )

    @Test
    fun `nothing active emits no pill`() = runTest {
        source.state().test {
            assertThat(awaitItem()).isNull()
            cancel()
        }
    }

    @Test
    fun `a timer appearing in the repository raises the pill`() = runTest {
        source.state().test {
            assertThat(awaitItem()).isNull()

            timers.set(listOf(running(left = 4.minutes)))

            assertThat(awaitItem()?.subject).isEqualTo(LivePillSubject.TimerSubject(7L, "Pasta"))
            cancel()
        }
    }

    @Test
    fun `the readout is driven at the shell's pill cadence`() = runTest {
        source.state().test {
            awaitItem()

            assertThat(ticker.requestedPeriods).containsExactly(ShellDefaults.PillTick)
            cancel()
        }
    }

    @Test
    fun `a tick advances the readout without a repository write`() = runTest {
        timers.set(listOf(running(left = 3.minutes)))

        source.state().test {
            assertThat(awaitItem()?.value).isEqualTo(3.minutes)

            elapsed.advance(60.seconds)
            ticker.tick()

            assertThat(awaitItem()?.value).isEqualTo(2.minutes)
            assertThat(timers.calls).isEmpty()
            cancel()
        }
    }

    @Test
    fun `a tick against a frozen clock emits nothing`() = runTest {
        timers.set(listOf(running(left = 3.minutes)))

        source.state().test {
            awaitItem()

            ticker.tick()
            ticker.tick()

            expectNoEvents()
            cancel()
        }
    }

    @Test
    fun `pausing the timer reaches the pill without waiting for a tick`() = runTest {
        val timer = running(left = 3.minutes)
        timers.set(listOf(timer))

        source.state().test {
            assertThat(awaitItem()?.mode).isEqualTo(LivePillMode.RUNNING)

            timers.set(listOf(pausedForm(timer)))

            assertThat(awaitItem()?.mode).isEqualTo(LivePillMode.PAUSED)
            cancel()
        }
    }

    @Test
    fun `emptying the repository lowers the pill`() = runTest {
        timers.set(listOf(running(left = 3.minutes)))

        source.state().test {
            assertThat(awaitItem()).isNotNull()

            timers.set(emptyList())

            assertThat(awaitItem()).isNull()
            cancel()
        }
    }

    @Test
    fun `a timer takes the pill over from a running stopwatch`() = runTest {
        stopwatch.set(
            StopwatchRun(
                state = StopwatchState.RUNNING,
                startedAtElapsedRealtime = now - 30.seconds,
            ),
        )

        source.state().test {
            assertThat(awaitItem()?.subject).isEqualTo(LivePillSubject.StopwatchSubject)

            timers.set(listOf(running(left = 3.minutes)))

            assertThat(awaitItem()?.subject).isEqualTo(LivePillSubject.TimerSubject(7L, "Pasta"))
            cancel()
        }
    }

    @Test
    fun `a fresh collector is never blank for a cadence`() = runTest {
        timers.set(listOf(running(left = 3.minutes)))

        source.state().test {
            assertThat(awaitItem()?.value).isEqualTo(3.minutes)
            cancel()
        }
    }
}
