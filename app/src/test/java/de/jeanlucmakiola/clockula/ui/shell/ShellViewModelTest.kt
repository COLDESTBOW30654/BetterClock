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
import de.jeanlucmakiola.clockula.testing.StopwatchEngineSeams
import de.jeanlucmakiola.clockula.testing.TimerEngineSeams
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.runningTimer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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

    private val timers = FakeTimerRepository(
        elapsed = FakeElapsedRealtimeClock(now),
        wall = FakeWallClock(wallInstant),
    )
    private val stopwatch = FakeStopwatchRepository()
    private val ticker = FakeTicker()

    /**
     * The pill's timer branch goes through the **real** engine over the same
     * repository (M6 D25): without it, pausing from the pill would leave the
     * expiry slot pointing at a dead deadline. The repository's call log is
     * therefore still what the older cases assert on.
     */
    private val seams = TimerEngineSeams(timers = timers, now = wallInstant, uptime = now)

    /**
     * And the stopwatch branch goes through the **real** [StopwatchEngine] over
     * the same repository (M7 D8): without it, pausing from the pill would
     * leave the shade showing a stopwatch that is no longer running. The stored
     * record — not a call log — is therefore what the stopwatch cases assert on.
     */
    private val stopwatchSeams =
        StopwatchEngineSeams(stopwatch = stopwatch, now = wallInstant, uptime = now)

    private fun viewModel() = ShellViewModel(
        source = LivePillSource(
            timers = timers,
            stopwatch = stopwatch,
            elapsed = FakeElapsedRealtimeClock(now),
            wall = FakeWallClock(wallInstant),
            ticker = ticker,
        ),
        timers = timers,
        stopwatchEngine = stopwatchSeams.engine,
        timerEngine = seams.engine,
    )

    private fun timerState(id: Long = 7L, mode: LivePillMode) = LivePillState(
        subject = LivePillSubject.TimerSubject(id, "Pasta"),
        mode = mode,
        value = 4.minutes,
        otherActiveTimers = 0,
    )

    private fun runningStopwatch(elapsedSoFar: Duration = 4.minutes): StopwatchRun = StopwatchRun(
        state = StopwatchState.RUNNING,
        accumulated = elapsedSoFar,
        startedAtElapsedRealtime = now,
    )

    private fun stopwatchState(mode: LivePillMode) = LivePillState(
        subject = LivePillSubject.StopwatchSubject,
        mode = mode,
        value = 4.minutes,
        otherActiveTimers = 0,
    )

    private fun pausedTimerRow(id: Long = 7L, left: Duration = 4.minutes): Timer =
        runningTimer().copy(
            id = id,
            state = TimerState.PAUSED,
            remaining = left,
            startedAtElapsedRealtime = null,
            endsAtElapsedRealtime = null,
            endsAtWallClock = null,
        )

    private fun expiredTimerRow(id: Long = 7L): Timer = runningTimer().copy(
        id = id,
        state = TimerState.EXPIRED,
        remaining = Duration.ZERO,
        startedAtElapsedRealtime = null,
        endsAtElapsedRealtime = null,
        endsAtWallClock = null,
    )

    private fun rowFor(mode: LivePillMode): Timer = when (mode) {
        LivePillMode.RUNNING -> runningTimerRow()
        LivePillMode.PAUSED -> pausedTimerRow()
        LivePillMode.EXPIRED -> expiredTimerRow()
    }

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
        timers.set(listOf(runningTimerRow()))

        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.RUNNING))

        assertThat(timers.calls.last()).isEqualTo("pause(7)")
    }

    @Test
    fun `the primary action resumes a paused timer`() = runTest(main.dispatcher) {
        timers.set(listOf(pausedTimerRow()))

        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.PAUSED))

        assertThat(timers.calls.last()).isEqualTo("start(7)")
    }

    @Test
    fun `the primary action pauses a running stopwatch`() = runTest(main.dispatcher) {
        stopwatch.set(runningStopwatch())

        viewModel().onPillPrimaryAction(stopwatchState(mode = LivePillMode.RUNNING))

        assertThat(stopwatch.currentRun().state).isEqualTo(StopwatchState.PAUSED)
    }

    @Test
    fun `the primary action resumes a paused stopwatch`() = runTest(main.dispatcher) {
        stopwatch.set(StopwatchRun(state = StopwatchState.PAUSED, accumulated = 4.minutes))

        viewModel().onPillPrimaryAction(stopwatchState(mode = LivePillMode.PAUSED))

        assertThat(stopwatch.currentRun().state).isEqualTo(StopwatchState.RUNNING)
    }

    @Test
    fun `an expired timer has nothing left to pause`() = runTest(main.dispatcher) {
        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.EXPIRED))

        assertThat(timers.calls + stopwatch.calls).isEmpty()
    }

    @Test
    fun `stop resets a timer in any mode and never deletes it`() = runTest(main.dispatcher) {
        val viewModel = viewModel()

        LivePillMode.entries.forEach { mode ->
            // Re-seeded, not re-created: `reset` is a no-op on a timer that is
            // already idle, and each mode is its own question.
            timers.set(listOf(rowFor(mode)))
            viewModel.onPillStop(timerState(mode = mode))
        }

        assertThat(timers.calls).containsExactly("reset(7)", "reset(7)", "reset(7)")
    }

    @Test
    fun `stop resets the stopwatch`() = runTest(main.dispatcher) {
        stopwatch.set(runningStopwatch())

        viewModel().onPillStop(stopwatchState(mode = LivePillMode.RUNNING))

        assertThat(stopwatch.currentRun()).isEqualTo(StopwatchRun())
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

    // --- M6 §5.14: the pill's timer branch goes through the engine (D25) ---

    /** §5.14 #1 */
    @Test
    fun `pausing from the pill cancels the expiry slot with it`() = runTest(main.dispatcher) {
        timers.set(listOf(runningTimerRow()))
        seams.engine.resync()

        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.RUNNING))

        assertThat(timers.timers().first().single().state to seams.scheduler.expiryAt)
            .isEqualTo(TimerState.PAUSED to null)
    }

    /** §5.14 #2 */
    @Test
    fun `resuming from the pill registers the deadline again`() = runTest(main.dispatcher) {
        timers.set(listOf(pausedTimerRow(left = 4.minutes)))

        viewModel().onPillPrimaryAction(timerState(mode = LivePillMode.PAUSED))

        assertThat(timers.timers().first().single().state to seams.scheduler.expiryAt)
            .isEqualTo(TimerState.RUNNING to now + 4.minutes)
    }

    /** §5.14 #3 */
    @Test
    fun `stopping a sounding timer from the pill closes the ring session`() = runTest(main.dispatcher) {
        timers.set(listOf(expiredTimerRow()))
        seams.ringState.set(wallInstant - 30.seconds)

        viewModel().onPillStop(timerState(mode = LivePillMode.EXPIRED))

        assertThat(timers.timers().first().single().state to seams.ringState.current())
            .isEqualTo(TimerState.IDLE to null)
    }

    /** §5.14 #4 */
    @Test
    fun `the stopwatch's half of the pill does not reach the timer engine`() = runTest(main.dispatcher) {
        val viewModel = viewModel()

        viewModel.onPillPrimaryAction(stopwatchState(mode = LivePillMode.RUNNING))
        viewModel.onPillStop(stopwatchState(mode = LivePillMode.RUNNING))

        assertThat(seams.scheduler.scheduled).isEmpty()
        assertThat(seams.service.transitions).isEmpty()
    }

    // --- M7 §5.9: the pill's stopwatch branch goes through the engine (D8) ---

    /** §5.9 #1 */
    @Test
    fun `pausing from the pill leaves the stopwatch service up`() = runTest(main.dispatcher) {
        stopwatch.set(runningStopwatch())

        viewModel().onPillPrimaryAction(stopwatchState(mode = LivePillMode.RUNNING))

        assertThat(stopwatch.currentRun().state).isEqualTo(StopwatchState.PAUSED)
        assertThat(stopwatchSeams.service.active).isTrue()
    }

    /** §5.9 #2 */
    @Test
    fun `stop resets the stopwatch and takes its service down`() = runTest(main.dispatcher) {
        stopwatch.set(runningStopwatch())
        val viewModel = viewModel()
        viewModel.onPillPrimaryAction(stopwatchState(mode = LivePillMode.RUNNING))

        viewModel.onPillStop(stopwatchState(mode = LivePillMode.PAUSED))

        assertThat(stopwatch.currentRun()).isEqualTo(StopwatchRun())
        assertThat(stopwatch.laps().first()).isEmpty()
        assertThat(stopwatchSeams.service.transitions.last()).isFalse()
    }

    /** §5.9 #3 */
    @Test
    fun `the timer's half of the pill does not reach the stopwatch engine`() =
        runTest(main.dispatcher) {
            timers.set(listOf(runningTimerRow()))
            val viewModel = viewModel()

            viewModel.onPillPrimaryAction(timerState(mode = LivePillMode.RUNNING))
            viewModel.onPillStop(timerState(mode = LivePillMode.RUNNING))

            assertThat(stopwatchSeams.service.transitions).isEmpty()
        }
}
