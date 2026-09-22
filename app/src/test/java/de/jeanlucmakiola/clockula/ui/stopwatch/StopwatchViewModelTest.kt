package de.jeanlucmakiola.clockula.ui.stopwatch

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.stopwatch.LapEntity
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchLaps
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.StopwatchEngineHarness
import de.jeanlucmakiola.clockula.testing.stopwatchEngineHarness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * §5.8 — 10 cases over the **real** [de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine],
 * the real repository, a real DataStore under a `@TempDir` and the fake ticker.
 * The four verbs go through the engine, not the repository, which is what keeps
 * the foreground service moving with the state (D2) — the service handle's
 * transitions are how a test proves the call took that route.
 */
class StopwatchViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private fun TestScope.viewModel(harness: StopwatchEngineHarness) = StopwatchViewModel(
        engine = harness.engine,
        source = StopwatchSource(harness.stopwatch, harness.elapsed, harness.ticker),
    ).also { viewModel -> backgroundScope.launch { viewModel.state.collect {} } }

    private fun StopwatchUiState.loaded(): StopwatchUiState.Loaded = this as StopwatchUiState.Loaded

    /** §5.8 #1 */
    @Test
    fun `the tab starts out loading, not idle`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val harness = stopwatchEngineHarness(tempDir)

        val viewModel = viewModel(harness)

        assertThat(viewModel.state.value).isEqualTo(StopwatchUiState.Loading)
        advanceUntilIdle()
        assertThat(viewModel.state.value).isInstanceOf(StopwatchUiState.Loaded::class.java)
    }

    /** §5.8 #2 */
    @Test
    fun `Start runs the stopwatch and brings the service up`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = stopwatchEngineHarness(tempDir)
            val viewModel = viewModel(harness)

            viewModel.onStart()
            advanceUntilIdle()

            assertThat(harness.storedRun().state).isEqualTo(StopwatchState.RUNNING)
            assertThat(harness.service.active).isTrue()
        }

    /** §5.8 #3 */
    @Test
    fun `Pause banks the run and leaves the service up`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = stopwatchEngineHarness(tempDir)
            val viewModel = viewModel(harness)
            viewModel.onStart()
            advanceUntilIdle()

            viewModel.onPause()
            advanceUntilIdle()

            assertThat(harness.storedRun().state).isEqualTo(StopwatchState.PAUSED)
            assertThat(harness.service.active).isTrue()
        }

    /** §5.8 #4 */
    @Test
    fun `Lap records a lap and the list grows by one`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = stopwatchEngineHarness(tempDir)
            val viewModel = viewModel(harness)
            viewModel.onStart()
            advanceUntilIdle()
            harness.elapsed.advance(10.seconds)
            viewModel.onLap()
            advanceUntilIdle()
            val before = viewModel.state.value.loaded().laps.size

            harness.elapsed.advance(10.seconds)
            viewModel.onLap()
            advanceUntilIdle()

            assertThat(harness.storedLaps().map { it.index }).containsExactly(1, 2).inOrder()
            assertThat(viewModel.state.value.loaded().laps).hasSize(before + 1)
        }

    /** §5.8 #5 */
    @Test
    fun `Reset empties the run, the laps and the shade`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = stopwatchEngineHarness(tempDir)
            val viewModel = viewModel(harness)
            viewModel.onStart()
            advanceUntilIdle()
            harness.elapsed.advance(10.seconds)
            viewModel.onLap()
            advanceUntilIdle()

            viewModel.onReset()
            advanceUntilIdle()

            assertThat(harness.storedRun().state).isEqualTo(StopwatchState.IDLE)
            assertThat(harness.storedLaps()).isEmpty()
            assertThat(harness.service.active).isFalse()
        }

    /** §5.8 #6 */
    @Test
    fun `Lap at the cap records nothing and the button stays disabled`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = stopwatchEngineHarness(tempDir)
            val viewModel = viewModel(harness)
            viewModel.onStart()
            advanceUntilIdle()
            (1..StopwatchLaps.MAX).forEach { index ->
                harness.lapDao.insert(
                    LapEntity(lapIndex = index, splitMillis = 1_000L, cumulativeMillis = index * 1_000L),
                )
            }
            harness.elapsed.advance(2_000.seconds)
            advanceUntilIdle()

            viewModel.onLap()
            advanceUntilIdle()

            assertThat(harness.storedLaps()).hasSize(StopwatchLaps.MAX)
            assertThat(viewModel.state.value.loaded().canLap).isFalse()
        }

    /** §5.8 #7 */
    @Test
    fun `Lap on a paused stopwatch records nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = stopwatchEngineHarness(tempDir)
            val viewModel = viewModel(harness)
            viewModel.onStart()
            advanceUntilIdle()
            viewModel.onPause()
            advanceUntilIdle()

            viewModel.onLap()
            advanceUntilIdle()

            assertThat(harness.storedLaps()).isEmpty()
        }

    /** §5.8 #8 — the checklist's "how the paused result is presented" (D26). */
    @Test
    fun `a run whose anchor a reboot invalidated is presented paused at the banked value`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = stopwatchEngineHarness(tempDir)
        val viewModel = viewModel(harness)
        viewModel.onStart()
        advanceUntilIdle()
        harness.elapsed.advance(20.seconds)
        viewModel.onLap()
        advanceUntilIdle()
        harness.elapsed.advance(20.seconds)
        viewModel.onLap()
        advanceUntilIdle()

        harness.elapsed.reboot(uptime = 5.seconds)
        harness.ticker.tick()
        advanceUntilIdle()

        val state = viewModel.state.value.loaded()
        assertThat(state.mode to state.elapsed).isEqualTo(StopwatchState.PAUSED to 40.seconds)
        assertThat(state.canLap).isFalse()
        assertThat(state.laps.map { it.index to it.kind }).containsExactly(
            3 to LapKind.IN_PROGRESS,
            2 to LapKind.RECORDED,
            1 to LapKind.RECORDED,
        ).inOrder()
        assertThat(state.laps.first().split).isEqualTo(Duration.ZERO)
    }

    /** §5.8 #9 */
    @Test
    fun `a readout writes nothing`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = stopwatchEngineHarness(tempDir)
        val viewModel = viewModel(harness)
        viewModel.onStart()
        advanceUntilIdle()
        val writes = harness.dataStore.writes
        val before = viewModel.state.value.loaded().elapsed

        repeat(3) {
            harness.elapsed.advance(1.seconds)
            harness.ticker.tick()
            advanceUntilIdle()
        }

        assertThat(viewModel.state.value.loaded().elapsed).isEqualTo(before + 3.seconds)
        assertThat(harness.dataStore.writes).isEqualTo(writes)
    }

    /** §5.8 #10 */
    @Test
    fun `two Starts in one frame start one run`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = stopwatchEngineHarness(tempDir)
        val viewModel = viewModel(harness)

        viewModel.onStart()
        viewModel.onStart()
        advanceUntilIdle()

        assertThat(harness.storedRun().startedAtElapsedRealtime).isEqualTo(harness.elapsed.value)
        assertThat(harness.service.transitions).containsExactly(true)
    }
}
