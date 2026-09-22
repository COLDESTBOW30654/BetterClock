package de.jeanlucmakiola.clockula.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.jeanlucmakiola.clockula.data.prefs.BootStateStore
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepositoryImpl
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchStateStore
import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine
import de.jeanlucmakiola.clockula.system.RebootRepair
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The **real** [StopwatchEngine] over the real [StopwatchRepositoryImpl], the
 * real [FakeLapDao] (which *extends* the abstract DAO, so `appendLap`'s real
 * `@Transaction` body is under test), a real DataStore under a `@TempDir` and
 * the real [RebootRepair] over a fake boot id — `TimerEngineHarness`'s
 * arrangement for the third engine (M7 D22).
 */
class StopwatchEngineHarness(
    tempDir: Path,
    storeScope: CoroutineScope,
    now: Instant = T0,
    uptime: Duration = 1_000.seconds,
    val lapDao: FakeLapDao = FakeLapDao(),
) {
    val wallClock: FakeWallClock = FakeWallClock(now)
    val elapsed: FakeElapsedRealtimeClock = FakeElapsedRealtimeClock(uptime)
    val service: FakeStopwatchServiceHandle = FakeStopwatchServiceHandle()
    val bootIds: FakeBootIdProvider = FakeBootIdProvider()
    val ticker: FakeTicker = FakeTicker()

    /** Counted, so "a readout writes nothing" is assertable without reaching into the store. */
    val dataStore: CountingPreferencesDataStore = CountingPreferencesDataStore(
        PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
        ),
    )

    val store: PrefStore = PrefStore(dataStore)

    val stopwatch: StopwatchRepository =
        StopwatchRepositoryImpl(lapDao, StopwatchStateStore(store), elapsed)

    val rebootRepair: RebootRepair = RebootRepair(
        bootIds = bootIds,
        bootState = BootStateStore(store),
        timers = RecordingTimerRepository(),
        stopwatch = stopwatch,
    )

    val engine: StopwatchEngine = StopwatchEngine(
        stopwatch = stopwatch,
        service = service,
        rebootRepair = rebootRepair,
        elapsed = elapsed,
        wall = wallClock,
    )

    /** The record as storage holds it right now. */
    suspend fun storedRun(): StopwatchRun = stopwatch.run().first()

    /** The lap table as storage holds it right now, ascending. */
    suspend fun storedLaps(): List<Lap> = stopwatch.laps().first()
}

/** The harness on `runTest`'s own scheduler, so nothing waits on a real clock. */
fun TestScope.stopwatchEngineHarness(
    tempDir: Path,
    now: Instant = T0,
    uptime: Duration = 1_000.seconds,
    lapDao: FakeLapDao = FakeLapDao(),
): StopwatchEngineHarness = StopwatchEngineHarness(
    tempDir = tempDir,
    storeScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
    now = now,
    uptime = uptime,
    lapDao = lapDao,
)
