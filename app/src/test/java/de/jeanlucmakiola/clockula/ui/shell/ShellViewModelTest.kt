package de.jeanlucmakiola.clockula.ui.shell

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.live.LivePillMode
import de.jeanlucmakiola.clockula.domain.live.LivePillState
import de.jeanlucmakiola.clockula.domain.live.LivePillSubject
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.FakeStopwatchRepository
import de.jeanlucmakiola.clockula.testing.FakeTicker
import de.jeanlucmakiola.clockula.testing.FakeTimerRepository
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.runningTimer
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * The pill's two buttons, and the promise behind them: the primary one pauses
 * or resumes whatever the pill is showing, and Stop is always `reset` — the
 * pill must not be able to destroy a timer the user will want again.
 */
class ShellViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val now = 1.hours
    private val wallInstant = instantAt(BERLIN, "2026-06-10T12:00")

    private val timers = FakeTimerRepository()
    private val stopwatch = FakeStopwatchRepository()
    private val ticker = FakeTicker()

    private fun viewModel() = ShellViewModel(
        source = LivePillSource(
            timers = timers,
            stopwatch = stopwatch,
            elapsed = FakeElapsedRealtimeClock(now),
            wall = FakeWallClock(wallInstant),
            ticker = ticker,
        ),
        timers = timers,
        stopwatch = stopwatch,
    )

    private fun timerState(id: Long = 7L, mode: LivePillMode) = LivePillState(
        subject = LivePillSubject.TimerSubject(id, "Pasta"),
        mode = mode,
        value = 4.minutes,
        otherActiveTimers = 0,
    )

    private fun stopwatchState(mode: LivePillMode) = LivePillState(
        subject = LivePillSubject.StopwatchSubject,
        mode = mode,
        value = 4.minutes,
        otherActiveTimers = 0,
    )

    private fun runningTimerRow(id: Long = 7L, left: Duration = 4.minutes): Timer =
        runningTimer().copy(
            id = id,
            state = TimerState.RUNNING,
            remaining = left,
            startedAtElapsedRealtime = Duration.ZERO,
            endsAtElapsedRealtime = now + left,
            endsAtWallClock = wallInstant + left,
        )

    @Test
    fun `the pill starts empty and then follows the source`() = runTest(main.dispatcher) {
        val viewModel = viewModel()

        viewModel.livePill.test {
            assertThat(awaitItem()).isNull()

            timers.set(listOf(runningTimerRow()))

            assertThat(awaitItem()?.subject).isEqualTo(LivePillSubject.TimerSubject(7L, "Pasta"))
            cancel()
        }
    }

    @Test
    fun `the primary action pauses a running timer`() = runTest(main.dispatcher) {
        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.RUNNING))

        assertThat(timers.calls.last()).isEqualTo("pause(7)")
    }

    @Test
    fun `the primary action resumes a paused timer`() = runTest(main.dispatcher) {
        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.PAUSED))

        assertThat(timers.calls.last()).isEqualTo("start(7)")
    }

    @Test
    fun `the primary action pauses a running stopwatch`() = runTest(main.dispatcher) {
        viewModel().onPillPrimaryAction(stopwatchState(mode = LivePillMode.RUNNING))

        assertThat(stopwatch.calls.last()).isEqualTo("pause()")
    }

    @Test
    fun `the primary action resumes a paused stopwatch`() = runTest(main.dispatcher) {
        viewModel().onPillPrimaryAction(stopwatchState(mode = LivePillMode.PAUSED))

        assertThat(stopwatch.calls.last()).isEqualTo("start()")
    }

    @Test
    fun `an expired timer has nothing left to pause`() = runTest(main.dispatcher) {
        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.EXPIRED))

        assertThat(timers.calls + stopwatch.calls).isEmpty()
    }

    @Test
    fun `stop resets a timer in any mode and never deletes it`() = runTest(main.dispatcher) {
        val viewModel = viewModel()

        LivePillMode.entries.forEach { viewModel.onPillStop(timerState(mode = it)) }

        assertThat(timers.calls).containsExactly("reset(7)", "reset(7)", "reset(7)")
    }

    @Test
    fun `stop resets the stopwatch`() = runTest(main.dispatcher) {
        viewModel().onPillStop(stopwatchState(mode = LivePillMode.RUNNING))

        assertThat(stopwatch.calls.last()).isEqualTo("reset()")
    }

    @Test
    fun `stopping the only active subject lowers the pill`() = runTest(main.dispatcher) {
        timers.set(listOf(runningTimerRow()))
        stopwatch.set(StopwatchRun(state = StopwatchState.IDLE))
        val viewModel = viewModel()

        viewModel.livePill.test {
            val showing = awaitItem()
            assertThat(showing).isNotNull()

            viewModel.onPillStop(showing!!)

            assertThat(awaitItem()).isNull()
            cancel()
        }
    }
}
