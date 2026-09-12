package de.jeanlucmakiola.clockula.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepositoryImpl
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepositoryImpl
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.nio.file.Path
import java.time.ZoneId
import kotlin.time.Instant

/**
 * The **real** [AlarmEngine] over the fake DAOs, the fake Android seams and a
 * real DataStore under a `@TempDir` — the arrangement `AlarmRingViewModelTest`
 * established, lifted so M5's two ViewModel suites do not repeat forty lines.
 */
class AlarmEngineHarness(
    tempDir: Path,
    storeScope: CoroutineScope,
    now: Instant = instantAt(BERLIN, "2026-06-10T05:00"),
    zone: ZoneId = BERLIN,
) {
    val alarmDao: FakeAlarmDao = FakeAlarmDao()
    val stateDao: FakeAlarmStateDao = FakeAlarmStateDao(alarms = alarmDao)
    val wallClock: FakeWallClock = FakeWallClock(now)
    val zones: FakeZoneProvider = FakeZoneProvider(zone)
    val scheduler: FakeAlarmScheduler = FakeAlarmScheduler()
    val ring: FakeRingCoordinator = FakeRingCoordinator()
    val notifier: FakeAlarmNotifier = FakeAlarmNotifier()
    val rebootRepair: RecordingRebootRepair = RecordingRebootRepair()
    val ticker: FakeTicker = FakeTicker()

    val alarms: AlarmRepositoryImpl = AlarmRepositoryImpl(alarmDao, wallClock)
    val states: AlarmStateRepositoryImpl = AlarmStateRepositoryImpl(stateDao)

    val settings: SettingsPrefs = SettingsPrefs(
        PrefStore(
            PreferenceDataStoreFactory.create(
                scope = storeScope,
                produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
            ),
        ),
    )

    val engine: AlarmEngine = AlarmEngine(
        alarms = alarms,
        states = states,
        settings = settings,
        scheduler = scheduler,
        ring = ring,
        notifier = notifier,
        rebootRepair = rebootRepair,
        wallClock = wallClock,
        zones = zones,
    )

    /** Inserts an alarm straight into storage, bypassing the engine. */
    suspend fun givenAlarm(
        id: Long = 1L,
        hour: Int = 7,
        minute: Int = 0,
        repeatDays: RepeatDays = RepeatDays.NONE,
        enabled: Boolean = true,
        skipNextOccurrence: Boolean = false,
        label: String = "Wake up",
        snoozeMinutes: Int? = null,
        snoozeLimit: Int? = null,
    ): Alarm {
        val alarm = alarmAt(
            id = id,
            hour = hour,
            minute = minute,
            repeatDays = repeatDays,
            enabled = enabled,
            skipNextOccurrence = skipNextOccurrence,
            label = label,
            snoozeMinutes = snoozeMinutes,
            snoozeLimit = snoozeLimit,
        )
        alarmDao.insert(AlarmMapper.toEntity(alarm))
        return alarm
    }

    /** Rings [alarmId] through the engine, exactly as a fire broadcast would. */
    suspend fun givenRinging(alarmId: Long, at: Instant) {
        wallClock.instant = at
        engine.onFire(alarmId, at)
    }
}

/** The harness on `runTest`'s own scheduler, so nothing waits on a real clock. */
fun TestScope.alarmEngineHarness(
    tempDir: Path,
    now: Instant = instantAt(BERLIN, "2026-06-10T05:00"),
    zone: ZoneId = BERLIN,
): AlarmEngineHarness = AlarmEngineHarness(
    tempDir = tempDir,
    storeScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
    now = now,
    zone = zone,
)
