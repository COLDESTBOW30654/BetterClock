package de.jeanlucmakiola.clockula.testing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import de.jeanlucmakiola.clockula.data.prefs.BootStateStore
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerMapper
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepositoryImpl
import de.jeanlucmakiola.clockula.data.timers.TimerRingStateStore
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.system.RebootRepair
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The **real** [TimerEngine] over the fake DAO, the three fake seams and a real
 * DataStore under a `@TempDir` — `AlarmEngineHarness`'s arrangement, for the
 * other engine. The reboot gate is the real [RebootRepair] over the real
 * repository, so "the second call of a boot does not repair again" is the
 * production gate and not a fake's counter.
 */
class TimerEngineHarness(
    tempDir: Path,
    storeScope: CoroutineScope,
    now: Instant = T0,
    uptime: Duration = 1_000.seconds,
    val timerDao: FakeTimerDao = FakeTimerDao(),
) {
    val wallClock: FakeWallClock = FakeWallClock(now)
    val elapsed: FakeElapsedRealtimeClock = FakeElapsedRealtimeClock(uptime)
    val scheduler: FakeTimerScheduler = FakeTimerScheduler()
    val service: FakeTimerServiceHandle = FakeTimerServiceHandle()
    val alarmRing: FakeAlarmRingStatus = FakeAlarmRingStatus()
    val bootIds: FakeBootIdProvider = FakeBootIdProvider()
    val ticker: FakeTicker = FakeTicker()

    val stateDao: FakeAlarmStateDao = FakeAlarmStateDao()
    val alarmScheduler: FakeAlarmScheduler = FakeAlarmScheduler()
    val ringCoordinator: FakeRingCoordinator = FakeRingCoordinator()

    /**
     * Counted, so "the session anchor was persisted **once** across three reads"
     * is assertable without reaching into the store (D15). Nothing else in an
     * engine pass writes a preference, so a count here is the anchor's.
     */
    val dataStore: CountingPreferencesDataStore = CountingPreferencesDataStore(
        PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
        ),
    )

    val store: PrefStore = PrefStore(dataStore)

    val settings: SettingsPrefs = SettingsPrefs(store)
    val ringState: TimerRingStateStore = TimerRingStateStore(store)
    val timers: TimerRepository = TimerRepositoryImpl(timerDao, elapsed, wallClock)
    val stopwatch: RecordingStopwatchRepository = RecordingStopwatchRepository()

    val rebootRepair: RebootRepair = RebootRepair(
        bootIds = bootIds,
        bootState = BootStateStore(store),
        timers = timers,
        stopwatch = stopwatch,
    )

    val engine: TimerEngine = TimerEngine(
        timers = timers,
        settings = settings,
        ringState = ringState,
        scheduler = scheduler,
        service = service,
        alarmRing = alarmRing,
        rebootRepair = rebootRepair,
        elapsed = elapsed,
        wall = wallClock,
    )

    /** Inserts a timer straight into storage, bypassing the engine. */
    suspend fun given(timer: Timer): Timer {
        timerDao.insert(TimerMapper.toEntity(timer))
        return timer
    }

    /** What the table holds for [id] right now, read through the mapper. */
    suspend fun stored(id: Long): Timer? = timers.find(id)
}

/** A [DataStore] that counts the transactions taken against it. */
class CountingPreferencesDataStore(
    private val delegate: DataStore<Preferences>,
) : DataStore<Preferences> {

    var writes: Int = 0
        private set

    override val data: Flow<Preferences> get() = delegate.data

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        writes++
        return delegate.updateData(transform)
    }
}

/** The harness on `runTest`'s own scheduler, so nothing waits on a real clock. */
fun TestScope.timerEngineHarness(
    tempDir: Path,
    now: Instant = T0,
    uptime: Duration = 1_000.seconds,
    timerDao: FakeTimerDao = FakeTimerDao(),
): TimerEngineHarness = TimerEngineHarness(
    tempDir = tempDir,
    storeScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
    now = now,
    uptime = uptime,
    timerDao = timerDao,
)
