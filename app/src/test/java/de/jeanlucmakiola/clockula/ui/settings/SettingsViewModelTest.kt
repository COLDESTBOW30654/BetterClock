package de.jeanlucmakiola.clockula.ui.settings

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepositoryImpl
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepositoryImpl
import de.jeanlucmakiola.clockula.data.appicon.LauncherEntry
import de.jeanlucmakiola.clockula.data.appicon.LauncherIcon
import de.jeanlucmakiola.clockula.data.appicon.LauncherName
import de.jeanlucmakiola.clockula.data.prefs.BootStateStore
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepositoryImpl
import de.jeanlucmakiola.clockula.data.timers.TimerRingStateStore
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeAlarmDao
import de.jeanlucmakiola.clockula.testing.FakeAlarmNotifier
import de.jeanlucmakiola.clockula.testing.FakeAlarmScheduler
import de.jeanlucmakiola.clockula.testing.FakeAlarmStateDao
import de.jeanlucmakiola.clockula.testing.FakeAlarmRingStatus
import de.jeanlucmakiola.clockula.testing.FakeBootIdProvider
import de.jeanlucmakiola.clockula.testing.FakeDeviceStateReader
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.FakeLauncherEntryManager
import de.jeanlucmakiola.clockula.testing.FakeRingtoneCatalog
import de.jeanlucmakiola.clockula.testing.FakeRingCoordinator
import de.jeanlucmakiola.clockula.testing.FakeRingtonePreviewer
import de.jeanlucmakiola.clockula.testing.FakeTimerDao
import de.jeanlucmakiola.clockula.testing.FakeTimerScheduler
import de.jeanlucmakiola.clockula.testing.FakeTimerServiceHandle
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import de.jeanlucmakiola.clockula.testing.FakeZoneProvider
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.RecordingRebootRepair
import de.jeanlucmakiola.clockula.testing.RecordingStopwatchRepository
import de.jeanlucmakiola.clockula.system.RebootRepair
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.floret.prefs.PrefStore
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.worldClockHarness
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.ThemeMode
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
import java.time.DayOfWeek
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The real [SettingsViewModel] over the real [de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs]
 * (a real DataStore under a `@TempDir`, exactly as [de.jeanlucmakiola.clockula.data.prefs.SettingsPrefsTest]
 * uses it) and the real [de.jeanlucmakiola.clockula.ui.worldclock.WorldClockSource] from
 * [de.jeanlucmakiola.clockula.testing.WorldClockHarness] — there is no engine to
 * go through here either (M10, mirrors M8's `WorldClockViewModelTest`).
 */
class SettingsViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    // The alarm engine "Silence after" re-measures a ring through, over fakes.
    private val alarmDao = FakeAlarmDao()
    private val stateDao = FakeAlarmStateDao(alarms = alarmDao)
    private val wallClock = FakeWallClock(instantAt(BERLIN, "2026-06-10T07:00"))
    private val alarmScheduler = FakeAlarmScheduler()
    private val ring = FakeRingCoordinator()
    private lateinit var alarmEngine: AlarmEngine

    /** The timer engine "Silence after" writes through, over fakes and the harness's own store. */
    private fun timerEngine(settings: SettingsPrefs, store: PrefStore): TimerEngine {
        val elapsed = FakeElapsedRealtimeClock(1_000.seconds)
        val timers = TimerRepositoryImpl(FakeTimerDao(), elapsed, wallClock)
        return TimerEngine(
            timers = timers,
            settings = settings,
            ringState = TimerRingStateStore(store),
            scheduler = FakeTimerScheduler(),
            service = FakeTimerServiceHandle(),
            alarmRing = FakeAlarmRingStatus(),
            rebootRepair = RebootRepair(
                bootIds = FakeBootIdProvider(),
                bootState = BootStateStore(store),
                timers = timers,
                stopwatch = RecordingStopwatchRepository(),
            ),
            elapsed = elapsed,
            wall = wallClock,
        )
    }

    private fun TestScope.newViewModel(
        tempDir: Path,
        launcher: FakeLauncherEntryManager = FakeLauncherEntryManager(),
    ): SettingsViewModel {
        val harness = worldClockHarness(tempDir)
        alarmEngine = AlarmEngine(
            alarms = AlarmRepositoryImpl(alarmDao, wallClock),
            states = AlarmStateRepositoryImpl(stateDao),
            settings = harness.settings,
            scheduler = alarmScheduler,
            ring = ring,
            notifier = FakeAlarmNotifier(),
            rebootRepair = RecordingRebootRepair(),
            wallClock = wallClock,
            zones = FakeZoneProvider(BERLIN),
        )
        return SettingsViewModel(
            settings = harness.settings,
            alarmEngine = alarmEngine,
            timerEngine = timerEngine(harness.settings, harness.store),
            ringtones = FakeRingtoneCatalog(),
            preview = FakeRingtonePreviewer(),
            worldClocks = harness.source,
            deviceState = FakeDeviceStateReader(),
            launcher = launcher,
            io = main.dispatcher,
        )
    }

    private fun TestScope.collecting(viewModel: SettingsViewModel): SettingsViewModel =
        viewModel.also { backgroundScope.launch { it.state.collect {} } }

    @Test
    fun `a fresh install loads the family defaults`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        // A standard dispatcher, so the initial Loading value is observable
        // before the collector's first resumption — the unconfined default
        // would otherwise race straight past it (WorldClockViewModelTest's
        // first test makes the same swap for the same reason).
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = collecting(newViewModel(tempDir))

        assertThat(viewModel.state.value).isEqualTo(SettingsUiState.Loading)
        advanceUntilIdle()

        val loaded = viewModel.state.value as SettingsUiState.Loaded
        assertThat(loaded.appearance.themeMode).isEqualTo(ThemeMode.SYSTEM)
        assertThat(loaded.defaults.snoozeMinutes).isEqualTo(10)
    }

    @Test
    fun `the launcher icon reads the component state and writes through`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val launcher = FakeLauncherEntryManager(LauncherEntry(LauncherIcon.PLAIN, LauncherName.CLOCK))
            val viewModel = newViewModel(tempDir, launcher)
            advanceUntilIdle()
            assertThat(viewModel.launcherEntry.value.icon).isEqualTo(LauncherIcon.PLAIN)

            viewModel.onLauncherIconSelected(LauncherIcon.BLOOM)
            advanceUntilIdle()

            assertThat(launcher.entry).isEqualTo(LauncherEntry.DEFAULT)
            assertThat(viewModel.launcherEntry.value).isEqualTo(LauncherEntry.DEFAULT)
        }

    @Test
    fun `a name picked before the first read keeps the stored icon`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val launcher = FakeLauncherEntryManager(LauncherEntry(LauncherIcon.PLAIN, LauncherName.CLOCK))
            val viewModel = newViewModel(tempDir, launcher)

            // No advance: the screen still shows the seeded default.
            viewModel.onLauncherNameSelected(LauncherName.CLOCKULA)
            advanceUntilIdle()

            val expected = LauncherEntry(LauncherIcon.PLAIN, LauncherName.CLOCKULA)
            assertThat(launcher.entry to viewModel.launcherEntry.value).isEqualTo(expected to expected)
        }

    @Test
    fun `the launcher name changes and the icon stays`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val launcher = FakeLauncherEntryManager(LauncherEntry(LauncherIcon.PLAIN, LauncherName.CLOCK))
            val viewModel = newViewModel(tempDir, launcher)
            advanceUntilIdle()

            viewModel.onLauncherNameSelected(LauncherName.CLOCKULA)
            advanceUntilIdle()

            val expected = LauncherEntry(LauncherIcon.PLAIN, LauncherName.CLOCKULA)
            assertThat(launcher.entry to viewModel.launcherEntry.value).isEqualTo(expected to expected)
        }

    @Test
    fun `the theme mode writes through`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()

        viewModel.onThemeModeSelected(ThemeMode.DARK)
        advanceUntilIdle()

        assertThat((viewModel.state.value as SettingsUiState.Loaded).appearance.themeMode)
            .isEqualTo(ThemeMode.DARK)
    }

    @Test
    fun `density, buttons and reduce motion write through`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()

        viewModel.onDensitySelected(LayoutDensity.COMPACT)
        viewModel.onActionStyleSelected(ActionStyle.SHAPES)
        viewModel.onReduceMotionChanged(true)
        advanceUntilIdle()

        val appearance = (viewModel.state.value as SettingsUiState.Loaded).appearance
        assertThat(Triple(appearance.density, appearance.actionStyle, appearance.reduceMotion))
            .isEqualTo(Triple(LayoutDensity.COMPACT, ActionStyle.SHAPES, true))
    }

    @Test
    fun `set timers with writes through`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()
        check((viewModel.state.value as SettingsUiState.Loaded).timerInput == TimerInput.KEYPAD)

        viewModel.onTimerInputSelected(TimerInput.FIELDS)
        advanceUntilIdle()

        assertThat((viewModel.state.value as SettingsUiState.Loaded).timerInput).isEqualTo(TimerInput.FIELDS)
    }

    @Test
    fun `dynamic colour writes through`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()

        viewModel.onDynamicColorChanged(false)
        advanceUntilIdle()

        assertThat((viewModel.state.value as SettingsUiState.Loaded).appearance.dynamicColor).isFalse()
    }

    @Test
    fun `every clock default setter writes through`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()

        viewModel.onVibrateChanged(false)
        viewModel.onSnoozeMinutesChanged(7)
        viewModel.onSnoozeLimitChanged(2)
        viewModel.onVolumeRampChanged(30)
        viewModel.onDismissChallengeChanged(DismissChallenge.MATH)
        viewModel.onAlarmSilenceAfterChanged(25)
        viewModel.onTimerSilenceAfterChanged(SilenceAfter.NEVER)
        advanceUntilIdle()

        val defaults = (viewModel.state.value as SettingsUiState.Loaded).defaults
        assertThat(defaults.vibrate).isFalse()
        assertThat(defaults.snoozeMinutes).isEqualTo(7)
        assertThat(defaults.snoozeLimit).isEqualTo(2)
        assertThat(defaults.volumeRampSeconds).isEqualTo(30)
        assertThat(defaults.dismissChallenge).isEqualTo(DismissChallenge.MATH)
        assertThat(defaults.alarmSilenceAfterMinutes).isEqualTo(25)
        assertThat(defaults.timerSilenceAfterMinutes).isEqualTo(SilenceAfter.NEVER)
    }

    @Test
    fun `changing the alarm silence-after re-measures a ring in progress`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val viewModel = collecting(newViewModel(tempDir))
            alarmDao.insert(AlarmMapper.toEntity(alarmAt(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)))
            alarmEngine.onFire(alarmId = 1L, scheduledFor = wallClock.instant)
            advanceUntilIdle()

            viewModel.onAlarmSilenceAfterChanged(25)
            advanceUntilIdle()

            assertThat(alarmScheduler.autoSilence?.fireAt).isEqualTo(wallClock.instant + 25.minutes)
    }

    @Test
    fun `the world clock's seconds switch writes through`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val viewModel = collecting(newViewModel(tempDir))
            advanceUntilIdle()

            viewModel.onWorldClockSecondsChanged(true)
            advanceUntilIdle()

            assertThat((viewModel.state.value as SettingsUiState.Loaded).worldClockSeconds).isTrue()
        }

    @Test
    fun `the week start writes through`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()
        assertThat((viewModel.state.value as SettingsUiState.Loaded).weekStart).isEqualTo(WeekStartPref.Auto)

        viewModel.onWeekStartChanged(WeekStartPref.Day(DayOfWeek.SATURDAY))
        advanceUntilIdle()

        assertThat((viewModel.state.value as SettingsUiState.Loaded).weekStart)
            .isEqualTo(WeekStartPref.Day(DayOfWeek.SATURDAY))
    }

    @Test
    fun `the compact home clock switch writes through`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val viewModel = collecting(newViewModel(tempDir))
            advanceUntilIdle()
            assertThat((viewModel.state.value as SettingsUiState.Loaded).compactHomeClock).isFalse()

            viewModel.onCompactHomeClockChanged(true)
            advanceUntilIdle()

            assertThat((viewModel.state.value as SettingsUiState.Loaded).compactHomeClock).isTrue()
        }

    @Test
    fun `choosing a default alarm ringtone writes through and closes the picker`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val viewModel = collecting(newViewModel(tempDir))
            advanceUntilIdle()

            viewModel.onOpenRingtonePicker(DefaultRingtoneKind.ALARM)
            advanceUntilIdle()
            assertThat(viewModel.ringtonePicker.value?.first).isEqualTo(DefaultRingtoneKind.ALARM)

            viewModel.onRingtoneChosen("content://media/2")
            advanceUntilIdle()

            assertThat(viewModel.ringtonePicker.value).isNull()
            assertThat((viewModel.state.value as SettingsUiState.Loaded).defaults.alarmRingtoneUri)
                .isEqualTo("content://media/2")
        }

    @Test
    fun `choosing a default timer ringtone does not touch the alarm default`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val viewModel = collecting(newViewModel(tempDir))
            advanceUntilIdle()

            viewModel.onOpenRingtonePicker(DefaultRingtoneKind.TIMER)
            advanceUntilIdle()
            viewModel.onRingtoneChosen("content://media/3")
            advanceUntilIdle()

            val defaults = (viewModel.state.value as SettingsUiState.Loaded).defaults
            assertThat(defaults.timerRingtoneUri).isEqualTo("content://media/3")
            assertThat(defaults.alarmRingtoneUri).isNull()
        }

    @Test
    fun `picking a home zone stores it`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()

        viewModel.onOpenHomeZonePicker()
        advanceUntilIdle()
        viewModel.onHomeZonePicked("Europe/Berlin")
        advanceUntilIdle()

        assertThat((viewModel.state.value as SettingsUiState.Loaded).defaults.homeZoneId)
            .isEqualTo("Europe/Berlin")
        assertThat(viewModel.zonePicker.value).isNull()
    }

    @Test
    fun `picking the device zone clears the stored home zone`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val viewModel = collecting(newViewModel(tempDir))
        advanceUntilIdle()
        viewModel.onOpenHomeZonePicker()
        advanceUntilIdle()
        viewModel.onHomeZonePicked("Europe/Berlin")
        advanceUntilIdle()

        viewModel.onOpenHomeZonePicker()
        advanceUntilIdle()
        viewModel.onHomeDeviceZonePicked()
        advanceUntilIdle()

        assertThat((viewModel.state.value as SettingsUiState.Loaded).defaults.homeZoneId).isNull()
    }
}
