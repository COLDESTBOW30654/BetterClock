package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchStateStore
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The stopwatch's run record. It is monotonic time and nothing else — no key
 * here may hold a wall-clock instant.
 */
class StopwatchPrefsTest {

    private fun TestScope.newDataStore(tempDir: Path): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
            produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
        )

    @Test
    fun `the stored run record holds no wall-clock value`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val store = StopwatchStateStore(PrefStore(dataStore))

        store.set(
            StopwatchRun(
                state = StopwatchState.RUNNING,
                accumulated = Duration.ZERO,
                startedAtElapsedRealtime = 1_000.seconds,
            ),
        )

        val snapshot = dataStore.data.first().asMap()
        assertThat(snapshot.values.filterIsInstance<Long>().filter { it >= 1_000_000_000_000L }).isEmpty()
        assertThat(snapshot.keys.map { it.name }).containsExactly(
            "stopwatch_state",
            "stopwatch_started_elapsed_millis",
            "stopwatch_accumulated_millis",
            "stopwatch_last_lap_cumulative_millis",
        )
    }

    @Test
    fun `a fresh install is the default run`(@TempDir tempDir: Path) = runTest {
        val store = StopwatchStateStore(PrefStore(newDataStore(tempDir)))

        assertThat(store.current()).isEqualTo(StopwatchRun())
    }

    @Test
    fun `a full record round-trips`(@TempDir tempDir: Path) = runTest {
        val store = StopwatchStateStore(PrefStore(newDataStore(tempDir)))
        val run = StopwatchRun(
            state = StopwatchState.PAUSED,
            accumulated = 42.seconds,
            startedAtElapsedRealtime = null,
            lastLapCumulative = 30.seconds,
        )

        store.set(run)

        assertThat(store.current()).isEqualTo(run)
    }

    @Test
    fun `an unknown stored state degrades to idle`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val store = StopwatchStateStore(PrefStore(dataStore))

        dataStore.updateData { stored ->
            stored.toMutablePreferences().apply { this[stringPreferencesKey("stopwatch_state")] = "SPINNING" }
        }

        assertThat(store.current().state).isEqualTo(StopwatchState.IDLE)
    }

    @Test
    fun `a whole record lands in a single emission`(@TempDir tempDir: Path) = runTest {
        val store = StopwatchStateStore(PrefStore(newDataStore(tempDir)))
        val seen = mutableListOf<StopwatchRun>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.run.toList(seen) }

        store.set(
            StopwatchRun(
                state = StopwatchState.RUNNING,
                accumulated = 42.seconds,
                startedAtElapsedRealtime = 1_000.seconds,
                lastLapCumulative = 30.seconds,
            ),
        )

        // Four keys, one transaction: a reader never sees RUNNING without its
        // anchor, or the new state beside the old accumulated total.
        assertThat(seen).containsExactly(
            StopwatchRun(),
            StopwatchRun(
                state = StopwatchState.RUNNING,
                accumulated = 42.seconds,
                startedAtElapsedRealtime = 1_000.seconds,
                lastLapCumulative = 30.seconds,
            ),
        ).inOrder()
    }

    @Test
    fun `clearing the start anchor removes its key`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val store = StopwatchStateStore(PrefStore(dataStore))
        store.set(
            StopwatchRun(state = StopwatchState.RUNNING, startedAtElapsedRealtime = 1_000.seconds),
        )

        store.set(StopwatchRun(state = StopwatchState.PAUSED, startedAtElapsedRealtime = null))

        assertThat(store.current().startedAtElapsedRealtime).isNull()
        assertThat(dataStore.data.first().asMap().keys.map { it.name })
            .doesNotContain("stopwatch_started_elapsed_millis")
    }
}
