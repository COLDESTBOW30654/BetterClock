package de.jeanlucmakiola.clockula.data.stopwatch

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchSnapshot
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.FakeLapDao
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The stopwatch over a real DataStore file and an in-memory lap table, so
 * "survives process death" is a real assertion rather than a fake's memory.
 */
class StopwatchRepositoryTest {

    private val dao = FakeLapDao()
    private val clock = FakeElapsedRealtimeClock(1_000.seconds)

    private fun TestScope.repository(
        tempDir: Path,
        job: Job = Job(),
        dao: FakeLapDao = this@StopwatchRepositoryTest.dao,
        clock: FakeElapsedRealtimeClock = this@StopwatchRepositoryTest.clock,
    ) = repository(tempDir.resolve("stopwatch_test.preferences_pb").toFile(), job, dao, clock)

    private fun TestScope.repository(
        file: File,
        job: Job,
        dao: FakeLapDao,
        clock: FakeElapsedRealtimeClock,
    ): StopwatchRepositoryImpl {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        return StopwatchRepositoryImpl(dao, StopwatchStateStore(PrefStore(dataStore)), clock)
    }

    @Test
    fun `a fresh install is idle at zero with no laps`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)

        assertThat(repository.run().first()).isEqualTo(StopwatchRun())
        assertThat(repository.laps().first()).isEmpty()
    }

    @Test
    fun `starting anchors on the monotonic clock`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)

        repository.start()

        assertThat(repository.run().first()).isEqualTo(
            StopwatchRun(
                state = StopwatchState.RUNNING,
                accumulated = Duration.ZERO,
                startedAtElapsedRealtime = 1_000.seconds,
                lastLapCumulative = Duration.ZERO,
            ),
        )
    }

    @Test
    fun `pausing banks the segment`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()

        clock.value = 1_030.seconds
        repository.pause()

        assertThat(repository.run().first()).isEqualTo(
            StopwatchRun(
                state = StopwatchState.PAUSED,
                accumulated = 30.seconds,
                startedAtElapsedRealtime = null,
                lastLapCumulative = Duration.ZERO,
            ),
        )
    }

    @Test
    fun `resuming keeps the accumulated time`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_030.seconds
        repository.pause()

        clock.value = 5_000.seconds
        repository.start()

        val run = repository.run().first()
        assertThat(run.accumulated).isEqualTo(30.seconds)
        assertThat(run.startedAtElapsedRealtime).isEqualTo(5_000.seconds)
        assertThat(run.snapshotAt(5_010.seconds).elapsed).isEqualTo(40.seconds)
    }

    @Test
    fun `the first lap's split equals its cumulative`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()

        clock.value = 1_012.seconds
        val lap = repository.lap()

        assertThat(lap).isEqualTo(Lap(index = 1, split = 12.seconds, cumulative = 12.seconds))
        assertThat(repository.laps().first()).containsExactly(lap)
    }

    @Test
    fun `the second lap's split is the difference from the first`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_012.seconds
        repository.lap()

        clock.value = 1_020.seconds
        val lap = repository.lap()

        assertThat(lap).isEqualTo(Lap(index = 2, split = 8.seconds, cumulative = 20.seconds))
        assertThat(repository.laps().first().map { it.index }).containsExactly(1, 2).inOrder()
    }

    @Test
    fun `lapping is only possible while running`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)

        assertThat(repository.lap()).isNull()

        repository.start()
        clock.value = 1_030.seconds
        repository.pause()

        assertThat(repository.lap()).isNull()
        assertThat(repository.laps().first()).isEmpty()
    }

    @Test
    fun `resetting clears the run and the laps`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_012.seconds
        repository.lap()
        clock.value = 1_020.seconds
        repository.lap()

        repository.reset()

        assertThat(repository.run().first()).isEqualTo(StopwatchRun())
        assertThat(repository.laps().first()).isEmpty()
    }

    @Test
    fun `a new run starts clean and a resumed one does not`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_012.seconds
        repository.lap()
        clock.value = 1_020.seconds
        repository.lap()

        repository.reset()
        repository.start()
        assertThat(repository.laps().first()).isEmpty()

        clock.value = 1_032.seconds
        repository.lap()
        clock.value = 1_040.seconds
        repository.lap()
        repository.pause()
        repository.start()

        assertThat(repository.laps().first()).hasSize(2)
    }

    @Test
    fun `the run survives process death`(@TempDir tempDir: Path) = runTest {
        val file = tempDir.resolve("stopwatch_test.preferences_pb").toFile()
        val firstProcess = Job()
        val before = repository(file, firstProcess, dao, clock)
        before.start()
        clock.value = 1_020.seconds
        before.lap()
        firstProcess.cancel()

        clock.value = 1_050.seconds
        val after = repository(file, Job(), dao, clock)

        val run = after.run().first()
        assertThat(run.state).isEqualTo(StopwatchState.RUNNING)
        assertThat(run.startedAtElapsedRealtime).isEqualTo(1_000.seconds)
        assertThat(run.snapshotAt(1_050.seconds).elapsed).isEqualTo(50.seconds)
        assertThat(after.laps().first().map { it.index }).containsExactly(1)
    }

    @Test
    fun `a reboot discards the lost segment rather than lying`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_012.seconds
        repository.lap()

        clock.reboot(5.seconds)

        assertThat(repository.run().first().snapshotAt(5.seconds)).isEqualTo(
            StopwatchSnapshot(elapsed = Duration.ZERO, isRunning = false, anchorIsStale = true),
        )
        assertThat(repository.laps().first().map { it.index }).containsExactly(1)
    }

    // --- M3: the post-reboot repair ---

    @Test
    fun `pausing after a reboot banks what was accumulated and invents no segment`(@TempDir tempDir: Path) =
        runTest {
            val repository = repository(tempDir)
            repository.start()
            clock.reboot(20.seconds)

            repository.pauseAfterReboot()

            val run = repository.run().first()
            assertThat(run.state).isEqualTo(StopwatchState.PAUSED)
            assertThat(run.accumulated).isEqualTo(Duration.ZERO)
            assertThat(run.startedAtElapsedRealtime).isNull()
        }

    @Test
    fun `pausing after a reboot leaves a paused or idle run untouched`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_030.seconds
        repository.pause()
        val paused = repository.run().first()

        repository.pauseAfterReboot()

        assertThat(repository.run().first()).isEqualTo(paused)
    }

    @Test
    fun `an idle run is not written at all by the reboot repair`(@TempDir tempDir: Path) = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
            produceFile = { tempDir.resolve("stopwatch_idle_test.preferences_pb").toFile() },
        )
        val repository = StopwatchRepositoryImpl(dao, StopwatchStateStore(PrefStore(dataStore)), clock)

        repository.pauseAfterReboot()

        assertThat(dataStore.data.first().asMap()).isEmpty()
    }

    @Test
    fun `the record written by the reboot repair still holds no wall-clock value`(@TempDir tempDir: Path) =
        runTest {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
                produceFile = { tempDir.resolve("stopwatch_keys_test.preferences_pb").toFile() },
            )
            val repository = StopwatchRepositoryImpl(dao, StopwatchStateStore(PrefStore(dataStore)), clock)
            repository.start()
            clock.reboot(20.seconds)

            repository.pauseAfterReboot()

            val snapshot = dataStore.data.first().asMap()
            assertThat(snapshot.values.filterIsInstance<Long>().filter { it >= 1_000_000_000_000L }).isEmpty()
            assertThat(snapshot.keys.map { it.name }).containsExactly(
                "stopwatch_state",
                "stopwatch_accumulated_millis",
                "stopwatch_last_lap_cumulative_millis",
            )
        }

    // --- M7 §5.6: the last lap's cumulative, which M7 is the first caller of ---

    /** §5.6 #1 */
    @Test
    fun `a lap records its own cumulative as the last lap's`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_020.seconds

        val lap = repository.lap()

        assertThat(repository.run().first().lastLapCumulative).isEqualTo(lap?.cumulative)
    }

    /** §5.6 #2 */
    @Test
    fun `resetting clears the last lap's cumulative`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_020.seconds
        repository.lap()

        repository.reset()

        assertThat(repository.run().first().lastLapCumulative).isEqualTo(Duration.ZERO)
    }

    /** §5.6 #3 */
    @Test
    fun `a fresh run starts with no last lap behind it`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_020.seconds
        repository.lap()
        repository.reset()

        repository.start()

        assertThat(repository.run().first().lastLapCumulative).isEqualTo(Duration.ZERO)
    }

    // --- M7 review: the floor the readout applies is banked, not only displayed ---

    /**
     * Review finding 2. A lap survives the segment the reboot repair discards, so
     * the reading is floored at it (D11) — and resuming has to bank that floor, or
     * the record ticks from below its own last lap while every surface shows the
     * floored value.
     */
    @Test
    fun `resuming banks the last lap's total when the reboot discarded the segment`(
        @TempDir tempDir: Path,
    ) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_060.seconds
        repository.lap()
        clock.reboot(5.seconds)
        repository.pauseAfterReboot()

        repository.start()

        val run = repository.run().first()
        assertThat(run.accumulated).isEqualTo(60.seconds)
        assertThat(run.startedAtElapsedRealtime).isEqualTo(5.seconds)
        assertThat(run.snapshotAt(15.seconds).elapsed).isEqualTo(70.seconds)
    }

    /** Review finding 1: a lap's cumulative can never fall below the previous lap's. */
    @Test
    fun `a lap after a discarded segment records the floored reading`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_060.seconds
        repository.lap()
        clock.reboot(5.seconds)
        repository.pauseAfterReboot()
        repository.start()

        clock.value = 15.seconds
        val lap = repository.lap()

        assertThat(lap).isEqualTo(Lap(index = 2, split = 10.seconds, cumulative = 70.seconds))
        assertThat(repository.run().first().lastLapCumulative).isEqualTo(70.seconds)
    }

    /** The same floor when the user pauses: banking less than was on screen is a jump backwards. */
    @Test
    fun `pausing never banks less than the last lap's total`(@TempDir tempDir: Path) = runTest {
        val repository = repository(tempDir)
        repository.start()
        clock.value = 1_060.seconds
        repository.lap()
        clock.reboot(5.seconds)

        repository.pause()

        assertThat(repository.run().first().accumulated).isEqualTo(60.seconds)
    }
}
