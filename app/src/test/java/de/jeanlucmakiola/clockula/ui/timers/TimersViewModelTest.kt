package de.jeanlucmakiola.clockula.ui.timers

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.timers.TimerEntity
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.testing.FakeTimerDao
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.TimerEngineHarness
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import de.jeanlucmakiola.clockula.testing.timerEngineHarness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * §5.12 — 12 cases over the real repository and a real `TimerEngine`. The six
 * verbs go through the engine, not the repository, which is what keeps the
 * expiry slot and the service moving with the state (D2) — and the expiry slot
 * is how a test proves the call took that route.
 */
class TimersViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val uptime: Duration = 1_000.seconds

    private val dao = SubscriptionCountingTimerDao()

    private fun TestScope.viewModel(harness: TimerEngineHarness) = TimersViewModel(
        timers = harness.timers,
        engine = harness.engine,
        settings = harness.settings,
        source = TimerListSource(harness.timers, harness.elapsed, harness.wallClock, harness.ticker),
        elapsed = harness.elapsed,
        appScope = this,
    ).also { viewModel -> backgroundScope.launch { viewModel.state.collect {} } }

    private fun TimersUiState.loaded(): TimersUiState.Loaded = this as TimersUiState.Loaded

    /** §5.12 #1 */
    @Test
    fun `the list starts out loading, not empty`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val harness = timerEngineHarness(tempDir, timerDao = dao)

        val viewModel = viewModel(harness)

        assertThat(viewModel.state.value).isEqualTo(TimersUiState.Loading)
    }

    /** §5.12 #2 */
    @Test
    fun `a timer stored underneath the list appears in it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            harness.given(idleTimer(id = 1L, label = "Pasta"))
            advanceUntilIdle()

            assertThat(viewModel.state.value.loaded().rows.map { it.id }).containsExactly(1L)
        }

    /** §5.12 #3 */
    @Test
    fun `starting a new timer creates it, runs it and registers its deadline`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir, timerDao = dao)
        val viewModel = viewModel(harness)
        advanceUntilIdle()

        viewModel.onStartNew(90.seconds)
        advanceUntilIdle()

        val stored = harness.stored(dao.stored.single().id)!!
        assertThat(listOf(stored.state, stored.duration, harness.scheduler.expiryAt))
            .containsExactly(TimerState.RUNNING, 90.seconds, uptime + 90.seconds)
            .inOrder()
    }

    /** §5.12 #4 */
    @Test
    fun `a double-tapped start creates one timer`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val harness = timerEngineHarness(tempDir, timerDao = dao)
        val viewModel = viewModel(harness)
        advanceUntilIdle()

        viewModel.onStartNew(90.seconds)
        viewModel.onStartNew(90.seconds)
        advanceUntilIdle()

        assertThat(dao.stored).hasSize(1)
    }

    /** §5.12 #5 */
    @Test
    fun `a duration outside the allowed range creates nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onStartNew(500.milliseconds)
            advanceUntilIdle()

            assertThat(dao.stored).isEmpty()
        }

    /** §5.12 #6 */
    @Test
    fun `pausing from the list cancels the expiry slot`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            harness.given(runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0))
            harness.engine.resync()
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onPause(1L)
            advanceUntilIdle()

            assertThat(harness.scheduler.expiryAt).isNull()
        }

    /** §5.12 #7 */
    @Test
    fun `deleting a sounding timer closes the ring session`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            harness.given(expiredTimer(id = 1L))
            harness.ringState.set(T0 - 30.seconds)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onDelete(1L)
            advanceUntilIdle()

            assertThat(harness.ringState.current()).isNull()
        }

    @Test
    fun `undo puts a deleted running timer back, still counting and registered`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            val timer = harness.given(runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0))
            harness.engine.resync()
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            viewModel.onDelete(1L)
            advanceUntilIdle()
            check(harness.scheduler.expiryAt == null)

            viewModel.onUndoDelete(checkNotNull(viewModel.pendingUndo.value))
            advanceUntilIdle()

            assertThat(listOf(harness.stored(1L), harness.scheduler.expiryAt, harness.service.active, viewModel.pendingUndo.value))
                .isEqualTo(listOf(timer, uptime + 4.minutes, true, null))
        }

    @Test
    fun `stop resets a running timer and its undo puts it back, still counting`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            val timer = harness.given(runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0))
            harness.engine.resync()
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            viewModel.onStop(1L)
            advanceUntilIdle()
            check(harness.stored(1L)?.state == TimerState.IDLE)
            check(viewModel.pendingUndo.value?.stopped == true)

            viewModel.onUndoDelete(checkNotNull(viewModel.pendingUndo.value))
            advanceUntilIdle()

            assertThat(listOf(harness.stored(1L), harness.scheduler.expiryAt, harness.service.active, viewModel.pendingUndo.value))
                .isEqualTo(listOf(timer, uptime + 4.minutes, true, null))
        }

    @Test
    fun `stopping a finished timer is its dismissal and offers no undo`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            harness.given(expiredTimer(id = 1L))
            harness.ringState.set(T0 - 30.seconds)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onStop(1L)
            advanceUntilIdle()

            assertThat(listOf(harness.stored(1L)?.state, viewModel.pendingUndo.value))
                .isEqualTo(listOf(TimerState.IDLE, null))
        }

    @Test
    fun `undo brings a finished timer back reset, not ringing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            harness.given(expiredTimer(id = 1L))
            harness.ringState.set(T0 - 30.seconds)
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            viewModel.onDelete(1L)
            advanceUntilIdle()

            viewModel.onUndoDelete(checkNotNull(viewModel.pendingUndo.value))
            advanceUntilIdle()

            assertThat(listOf(harness.stored(1L)?.state, harness.ringState.current()))
                .isEqualTo(listOf(TimerState.IDLE, null))
        }

    /** §5.12 #8 */
    @Test
    fun `the stored presets are part of the loaded state`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            harness.settings.setTimerPresets(listOf(2.minutes, 20.minutes))
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            assertThat(viewModel.state.value.loaded().presets)
                .containsExactly(2.minutes, 20.minutes)
                .inOrder()
        }

    /** §5.12 #9 */
    @Test
    fun `saving a preset keeps the set ascending`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir, timerDao = dao)
        harness.settings.setTimerPresets(listOf(1.minutes, 5.minutes))
        val viewModel = viewModel(harness)
        advanceUntilIdle()

        viewModel.onSavePreset(3.minutes)
        advanceUntilIdle()

        assertThat(viewModel.state.value.loaded().presets)
            .containsExactly(1.minutes, 3.minutes, 5.minutes)
            .inOrder()
    }

    /** §5.12 #10 */
    @Test
    fun `saving a preset that is already there changes nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            harness.settings.setTimerPresets(listOf(1.minutes, 5.minutes))
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onSavePreset(5.minutes)
            advanceUntilIdle()

            assertThat(viewModel.state.value.loaded().presets)
                .containsExactly(1.minutes, 5.minutes)
                .inOrder()
        }

    /** §5.12 #11 */
    @Test
    fun `removing a preset leaves the rest`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir, timerDao = dao)
        harness.settings.setTimerPresets(listOf(1.minutes, 5.minutes, 10.minutes))
        val viewModel = viewModel(harness)
        advanceUntilIdle()

        viewModel.onRemovePreset(5.minutes)
        advanceUntilIdle()

        assertThat(viewModel.state.value.loaded().presets)
            .containsExactly(1.minutes, 10.minutes)
            .inOrder()
    }

    /** §5.12 #12 */
    @Test
    fun `two collectors subscribe the repository once`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir, timerDao = dao)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            backgroundScope.launch { viewModel.state.collect {} }
            advanceUntilIdle()

            assertThat(dao.subscriptions).isEqualTo(1)
        }

    /** Counts the collectors the observing flow actually acquires. */
    private class SubscriptionCountingTimerDao : FakeTimerDao() {
        var subscriptions: Int = 0
            private set

        override fun observeAll(): Flow<List<TimerEntity>> =
            super.observeAll().onStart { subscriptions++ }
    }
}
