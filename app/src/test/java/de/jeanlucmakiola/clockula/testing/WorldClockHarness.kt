package de.jeanlucmakiola.clockula.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.jeanlucmakiola.clockula.data.prefs.ClockPrefs
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepositoryImpl
import de.jeanlucmakiola.clockula.data.zones.ZoneDirectory
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.ui.worldclock.WorldClockSource
import de.jeanlucmakiola.clockula.ui.worldclock.WorldClockViewModel
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.nio.file.Path
import kotlin.time.Instant

/**
 * The **real** [WorldClockViewModel] over the real [WorldClockSource], the real
 * [ZoneDirectory], the real [WorldClockRepositoryImpl] across [FakeWorldClockDao]
 * (which *extends* the abstract DAO, so `addIfAbsent` and `reorder`'s real
 * `@Transaction` bodies are under test) and a real DataStore under a `@TempDir`
 * — `StopwatchEngineHarness`'s arrangement, for a tab with no engine (M8 D23).
 */
class WorldClockHarness(
    tempDir: Path,
    storeScope: CoroutineScope,
    io: CoroutineDispatcher,
    now: Instant = T0,
    val dao: FakeWorldClockDao = FakeWorldClockDao(),
) {
    val wallClock: FakeWallClock = FakeWallClock(now)
    val zones: FakeZoneProvider = FakeZoneProvider()
    val ticker: FakeTicker = FakeTicker()
    val clockChanges: FakeClockChanges = FakeClockChanges()
    val names: FakeZoneNames = FakeZoneNames()

    val store: PrefStore = PrefStore(
        PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
        ),
    )

    val settings: SettingsPrefs = SettingsPrefs(store)

    val worldClocks: WorldClockRepository = WorldClockRepositoryImpl(dao)

    val directory: ZoneDirectory = ZoneDirectory(names, zones, io)

    internal val source: WorldClockSource = WorldClockSource(
        worldClocks = worldClocks,
        settings = settings,
        directory = directory,
        zones = zones,
        wallClock = wallClock,
        ticker = ticker,
        clockChanges = clockChanges,
    )

    val viewModel: WorldClockViewModel = WorldClockViewModel(
        worldClocks = worldClocks,
        settings = settings,
        source = source,
    )

    /** The table as storage holds it right now, in `sort_order` then `id`. */
    suspend fun stored(): List<WorldClock> = worldClocks.worldClocks().first()

    /** `home_zone_id` as the store holds it right now. */
    suspend fun storedHomeZoneId(): String? = store.flow(ClockPrefs.homeZoneId).first()
}

/** The harness on `runTest`'s own scheduler, so nothing waits on a real clock. */
fun TestScope.worldClockHarness(
    tempDir: Path,
    now: Instant = T0,
    dao: FakeWorldClockDao = FakeWorldClockDao(),
): WorldClockHarness = WorldClockHarness(
    tempDir = tempDir,
    storeScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
    io = UnconfinedTestDispatcher(testScheduler),
    now = now,
    dao = dao,
)
