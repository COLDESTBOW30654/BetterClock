package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeEffects
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverSettings
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.PrefStore
import de.jeanlucmakiola.floret.prefs.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.DayOfWeek
import kotlin.time.Duration.Companion.minutes

/**
 * Clockula's appearance preferences over a real DataStore, one temp file per
 * test. These values feed the theme before the first frame, so a missing or
 * corrupted one must resolve rather than throw.
 */
class SettingsPrefsTest {

    /**
     * One store's worth of lifetime. DataStore keeps a registry of the files it
     * has open and refuses a second store over a live one, so a test that wants
     * to *reopen* a file has to end the first scope first — the way a process
     * ending is what really releases the file.
     */
    private fun TestScope.newScope(): CoroutineScope =
        CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())

    private fun newDataStore(tempDir: Path, scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
        )

    private fun TestScope.newDataStore(tempDir: Path): DataStore<Preferences> =
        newDataStore(tempDir, newScope())

    @Test
    fun `a fresh install follows the system theme with dynamic colour on`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        val appearance = listOf(prefs.themeMode.first(), prefs.dynamicColor.first())

        assertThat(appearance).containsExactly(ThemeMode.SYSTEM, true).inOrder()
    }

    @Test
    fun `the theme mode round-trips`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setThemeMode(ThemeMode.DARK)

        assertThat(prefs.themeMode.first()).isEqualTo(ThemeMode.DARK)
    }

    @Test
    fun `the pure-black theme mode round-trips`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setThemeMode(ThemeMode.BLACK)

        assertThat(prefs.themeMode.first()).isEqualTo(ThemeMode.BLACK)
    }

    @Test
    fun `backup settings are applied together using normal preference clamps`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.applyBackup(
            BackupSettings(
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                defaults = ClockDefaults(
                    snoozeMinutes = 99,
                    volumeRampSeconds = 99,
                    alarmRingtoneUri = "  ",
                    alarmSilenceAfterMinutes = 25,
                    timerSilenceAfterMinutes = 999,
                    volumeButtons = VolumeButtonAction.NOTHING,
                    timerVibrate = false,
                    timerVolumeRampSeconds = 99,
                    automaticLocalClock = false,
                ),
                timerPresets = listOf(5.minutes, 1.minutes, 5.minutes),
                worldClockSeconds = false,
                compactHomeClock = true,
                quickTileDuration = 2.minutes,
                screenSaver = ScreenSaverSettings(ScreenSaverStyle.ANALOG, nightMode = true),
                weekStart = WeekStartPref.Day(DayOfWeek.MONDAY),
                density = LayoutDensity.COMPACT,
                actionStyle = ActionStyle.SHAPES,
                reduceMotion = true,
                timerInput = TimerInput.FIELDS,
            ),
        )

        assertThat(prefs.themeMode.first()).isEqualTo(ThemeMode.DARK)
        val appearance = prefs.appearance.first()
        assertThat(Triple(appearance.density, appearance.actionStyle, appearance.reduceMotion))
            .isEqualTo(Triple(LayoutDensity.COMPACT, ActionStyle.SHAPES, true))
        assertThat(prefs.dynamicColor.first()).isFalse()
        assertThat(prefs.currentDefaults().snoozeMinutes).isEqualTo(60)
        assertThat(prefs.currentDefaults().volumeRampSeconds).isEqualTo(60)
        assertThat(prefs.currentDefaults().alarmRingtoneUri).isNull()
        assertThat(prefs.currentDefaults().alarmSilenceAfterMinutes).isEqualTo(25)
        assertThat(prefs.currentDefaults().timerSilenceAfterMinutes).isEqualTo(SilenceAfter.NEVER)
        assertThat(prefs.currentDefaults().volumeButtons).isEqualTo(VolumeButtonAction.NOTHING)
        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
        assertThat(prefs.currentDefaults().timerVolumeRampSeconds).isEqualTo(60)
        assertThat(prefs.currentDefaults().automaticLocalClock).isFalse()
        assertThat(prefs.compactHomeClock.first()).isTrue()
        assertThat(prefs.timerInput.first()).isEqualTo(TimerInput.FIELDS)
        assertThat(prefs.timerPresets.first()).containsExactly(1.minutes, 5.minutes).inOrder()
        assertThat(prefs.quickTileDuration.first()).isEqualTo(2.minutes)
        assertThat(prefs.screenSaver.first()).isEqualTo(ScreenSaverSettings(ScreenSaverStyle.ANALOG, nightMode = true))
        assertThat(prefs.weekStart.first()).isEqualTo(WeekStartPref.Day(DayOfWeek.MONDAY))
    }

    // --- #30: week start ---

    @Test
    fun `a fresh install follows the locale's week`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        assertThat(prefs.weekStart.first()).isEqualTo(WeekStartPref.Auto)
    }

    @Test
    fun `a pinned week start round-trips, and so does going back to automatic`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setWeekStart(WeekStartPref.Day(DayOfWeek.SATURDAY))
        assertThat(prefs.weekStart.first()).isEqualTo(WeekStartPref.Day(DayOfWeek.SATURDAY))

        prefs.setWeekStart(WeekStartPref.Auto)
        assertThat(prefs.weekStart.first()).isEqualTo(WeekStartPref.Auto)
    }

    @Test
    fun `the week start is written under Calendula's key name`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        prefs.setWeekStart(WeekStartPref.Day(DayOfWeek.MONDAY))

        assertThat(dataStore.data.first()[stringPreferencesKey("week_start")]).isEqualTo("MONDAY")
    }

    @Test
    fun `a corrupted week start falls back to the locale's`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.updateData { stored ->
            stored.toMutablePreferences().apply { this[stringPreferencesKey("week_start")] = "FUNDAY" }
        }

        assertThat(prefs.weekStart.first()).isEqualTo(WeekStartPref.Auto)
    }

    @Test
    fun `the screen saver starts digital with night mode off, and both choices round-trip`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        assertThat(prefs.screenSaver.first()).isEqualTo(ScreenSaverSettings())

        prefs.setScreenSaverStyle(ScreenSaverStyle.ANALOG)
        prefs.setScreenSaverNightMode(true)

        assertThat(prefs.screenSaver.first()).isEqualTo(ScreenSaverSettings(ScreenSaverStyle.ANALOG, nightMode = true))
    }

    @Test
    fun `the dynamic colour choice round-trips`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setDynamicColor(false)

        assertThat(prefs.dynamicColor.first()).isFalse()
    }

    @Test
    fun `appearance carries both stored choices`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setThemeMode(ThemeMode.DARK)
        prefs.setDynamicColor(false)

        val appearance = prefs.appearance.first()

        assertThat(appearance).isEqualTo(Appearance(ThemeMode.DARK, dynamicColor = false))
    }

    @Test
    fun `the theme mode is written under the family's key name`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        prefs.setThemeMode(ThemeMode.LIGHT)

        assertThat(dataStore.data.first()[stringPreferencesKey("theme_mode")]).isEqualTo("LIGHT")
    }

    @Test
    fun `a corrupted theme mode falls back to following the system`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.updateData { stored ->
            stored.toMutablePreferences().apply { this[stringPreferencesKey("theme_mode")] = "FUNDAY" }
        }

        assertThat(prefs.themeMode.first()).isEqualTo(ThemeMode.SYSTEM)
    }

    @Test
    fun `the theme mode does not re-emit when an unrelated preference is written`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.themeMode.test {
            assertThat(awaitItem()).isEqualTo(ThemeMode.SYSTEM)

            prefs.setDynamicColor(true)

            expectNoEvents()
            cancel()
        }
    }

    // --- issue #1: bedtime ---

    @Test
    fun `a fresh install has bedtime off`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        assertThat(prefs.currentBedtime()).isEqualTo(BedtimeSettings())
    }

    @Test
    fun `the bedtime schedule survives process death`(@TempDir tempDir: Path) = runTest {
        val stored = BedtimeSettings(
            enabled = true,
            bedtime = TimeOfDay(0, 30),
            wakeTime = TimeOfDay(8, 15),
            days = RepeatDays.WEEKENDS,
            reminderMinutes = 45,
            effects = BedtimeEffects(grayscale = false, dimWallpaper = false, darkTheme = true, hideAlwaysOnDisplay = true),
        )
        val firstProcess = newScope()
        SettingsPrefs(PrefStore(newDataStore(tempDir, firstProcess))).setBedtime(stored)
        firstProcess.coroutineContext.job.cancelAndJoin()

        val reopened = SettingsPrefs(PrefStore(newDataStore(tempDir, newScope())))

        assertThat(reopened.currentBedtime()).isEqualTo(stored)
    }

    @Test
    fun `a corrupt bedtime value reads back clamped`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        dataStore.edit {
            it[intPreferencesKey("bedtime_start_minutes")] = 5_000
            it[intPreferencesKey("bedtime_reminder_minutes")] = -3
        }

        val bedtime = SettingsPrefs(PrefStore(dataStore)).currentBedtime()

        assertThat(bedtime.bedtime).isEqualTo(TimeOfDay(23, 59))
        assertThat(bedtime.reminderMinutes).isEqualTo(0)
    }

    // --- #22: the timers' own vibration and ramp ---

    @Test
    fun `the timer settings are their own, apart from the alarm ones`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setVibrate(true)
        prefs.setVolumeRampSeconds(30)
        prefs.setTimerVibrate(false)
        prefs.setTimerVolumeRampSeconds(10)

        val defaults = prefs.currentDefaults()
        assertThat(defaults.vibrate).isTrue()
        assertThat(defaults.volumeRampSeconds).isEqualTo(30)
        assertThat(defaults.timerVibrate).isFalse()
        assertThat(defaults.timerVolumeRampSeconds).isEqualTo(10)
    }

    @Test
    fun `settling copies the alarm default, as timers did before`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setVibrate(false)

        prefs.settleTimerVibrate()
        // Settled, so the two now move apart.
        prefs.setVibrate(true)

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
    }

    @Test
    fun `an install that never touched alarm vibration keeps vibrating its timers`(
        @TempDir tempDir: Path,
    ) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.settleTimerVibrate()
        prefs.setVibrate(false)

        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `settling never overwrites a choice`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setTimerVibrate(false)

        prefs.settleTimerVibrate()

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
    }

    @Test
    fun `the timer ramp is clamped like the alarm ramp`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setTimerVolumeRampSeconds(-5)

        assertThat(prefs.currentDefaults().timerVolumeRampSeconds).isEqualTo(0)
    }

    // --- M4: the one-shot notification permission request ---

    @Test
    fun `a fresh install has not been asked for the notification permission`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        assertThat(prefs.notificationPermissionAsked.first()).isFalse()
    }

    @Test
    fun `having asked once survives process death`(@TempDir tempDir: Path) = runTest {
        val firstProcess = newScope()
        SettingsPrefs(PrefStore(newDataStore(tempDir, firstProcess))).markNotificationPermissionAsked()

        // The process death: the store's scope dies with the process, and that
        // is also what lets the file be opened again.
        firstProcess.coroutineContext.job.cancelAndJoin()

        val reopened = SettingsPrefs(PrefStore(newDataStore(tempDir, newScope())))

        assertThat(reopened.notificationPermissionAsked.first()).isTrue()
    }

    @Test
    fun `the asked flag does not re-emit when an unrelated preference is written`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.notificationPermissionAsked.test {
            assertThat(awaitItem()).isFalse()

            prefs.setSnoozeMinutes(7)

            expectNoEvents()
            cancel()
        }
    }
}
