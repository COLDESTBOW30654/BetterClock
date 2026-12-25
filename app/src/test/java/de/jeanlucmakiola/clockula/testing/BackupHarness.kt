package de.jeanlucmakiola.clockula.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.backup.BackupEngine
import de.jeanlucmakiola.clockula.bedtime.BedtimeEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepositoryImpl
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepositoryImpl
import de.jeanlucmakiola.clockula.data.backup.BackupRepositoryImpl
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerMapper
import de.jeanlucmakiola.clockula.data.timers.TimerRepositoryImpl
import de.jeanlucmakiola.clockula.data.timers.TimerRingStateStore
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockMapper
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepositoryImpl
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.nio.file.Path
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * [BackupEngine] over both real engines, the real repositories, the fake DAOs
 * and one DataStore — the same shape [InteropHarness] builds for M9, extended
 * with world clocks for M10's backup.
 */
class BackupHarness(
    tempDir: Path,
    storeScope: CoroutineScope,
    now: Instant = instantAt(BERLIN, "2026-06-10T05:00"),
    zone: ZoneId = BERLIN,
    uptime: Duration = 1_000.seconds,
) {
    val alarmDao: FakeAlarmDao = FakeAlarmDao()
    val stateDao: FakeAlarmStateDao = FakeAlarmStateDao(alarms = alarmDao)
    val timerDao: FakeTimerDao = FakeTimerDao()
    val worldClockDao: FakeWorldClockDao = FakeWorldClockDao()
    val backupDao: FakeBackupDao = FakeBackupDao(alarmDao, timerDao, worldClockDao)

    val wallClock: FakeWallClock = FakeWallClock(now)
    val elapsed: FakeElapsedRealtimeClock = FakeElapsedRealtimeClock(uptime)
    val zones: FakeZoneProvider = FakeZoneProvider(zone)

    val alarmScheduler: FakeAlarmScheduler = FakeAlarmScheduler()
    val ring: FakeRingCoordinator = FakeRingCoordinator()
    val notifier: FakeAlarmNotifier = FakeAlarmNotifier()
    val timerScheduler: FakeTimerScheduler = FakeTimerScheduler()
    val timerService: FakeTimerServiceHandle = FakeTimerServiceHandle()
    val alarmRing: FakeAlarmRingStatus = FakeAlarmRingStatus()
    val rebootRepair: RecordingRebootRepair = RecordingRebootRepair()

    val store: PrefStore = PrefStore(
        PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
        ),
    )

    val settings: SettingsPrefs = SettingsPrefs(store)
    val ringState: TimerRingStateStore = TimerRingStateStore(store)

    val alarms: AlarmRepositoryImpl = AlarmRepositoryImpl(alarmDao, wallClock)
    val states: AlarmStateRepositoryImpl = AlarmStateRepositoryImpl(stateDao)
    val timers: TimerRepositoryImpl = TimerRepositoryImpl(timerDao, elapsed, wallClock)
    val worldClocks: WorldClockRepositoryImpl = WorldClockRepositoryImpl(worldClockDao)
    val repeatTemplates: FakeRepeatTemplateRepository = FakeRepeatTemplateRepository()
    val holidays: FakeHolidayRepository = FakeHolidayRepository()
    val backupRepository: BackupRepositoryImpl =
        BackupRepositoryImpl(alarms, timers, worldClocks, repeatTemplates, holidays, backupDao, wallClock)

    val alarmEngine: AlarmEngine = AlarmEngine(
        alarms = alarms,
        states = states,
        settings = settings,
        scheduler = alarmScheduler,
        ring = ring,
        notifier = notifier,
        rebootRepair = rebootRepair,
        wallClock = wallClock,
        zones = zones,
        holidays = holidays,
    )

    val timerEngine: TimerEngine = TimerEngine(
        timers = timers,
        settings = settings,
        ringState = ringState,
        scheduler = timerScheduler,
        service = timerService,
        alarmRing = alarmRing,
        rebootRepair = rebootRepair,
        elapsed = elapsed,
        wall = wallClock,
    )

    val bedtimeScheduler: FakeBedtimeScheduler = FakeBedtimeScheduler()
    val bedtimeMode: FakeBedtimeMode = FakeBedtimeMode()

    val bedtimeEngine: BedtimeEngine = BedtimeEngine(
        settings = settings,
        scheduler = bedtimeScheduler,
        mode = bedtimeMode,
        notifier = FakeBedtimeNotifier(),
        wallClock = wallClock,
        zones = zones,
    )

    val backupEngine: BackupEngine = BackupEngine(
        repository = backupRepository,
        settings = settings,
        alarmEngine = alarmEngine,
        timerEngine = timerEngine,
        bedtimeEngine = bedtimeEngine,
        wallClock = wallClock,
    )

    init {
        alarmDao.onDeleted = { stateDao.deleteByAlarmId(it) }
    }

    suspend fun givenAlarm(alarm: Alarm): Alarm {
        alarmDao.insert(AlarmMapper.toEntity(alarm))
        return alarm
    }

    suspend fun givenTimer(timer: Timer): Timer {
        timerDao.insert(TimerMapper.toEntity(timer))
        return timer
    }

    suspend fun givenWorldClock(clock: WorldClock): WorldClock {
        worldClockDao.insert(WorldClockMapper.toEntity(clock))
        return clock
    }

    /** Rings [alarmId] through the engine, exactly as a fire broadcast would. */
    suspend fun givenRinging(alarmId: Long, at: Instant) {
        wallClock.instant = at
        alarmEngine.onFire(alarmId, at)
    }

    suspend fun storedAlarms(): List<Alarm> = alarmDao.stored.map(AlarmMapper::toDomain)

    suspend fun storedTimers(): List<Timer> = timerDao.stored.map(TimerMapper::toDomain)

    suspend fun storedWorldClocks(): List<WorldClock> = worldClockDao.stored.map(WorldClockMapper::toDomain)
}

/** The harness on `runTest`'s own scheduler, so nothing waits on a real clock. */
fun TestScope.backupHarness(
    tempDir: Path,
    now: Instant = instantAt(BERLIN, "2026-06-10T05:00"),
    zone: ZoneId = BERLIN,
): BackupHarness = BackupHarness(
    tempDir = tempDir,
    storeScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
    now = now,
    zone = zone,
)
