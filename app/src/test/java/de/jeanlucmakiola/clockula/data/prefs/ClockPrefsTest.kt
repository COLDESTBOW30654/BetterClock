package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.floret.prefs.PrefStore
import de.jeanlucmakiola.floret.prefs.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/**
 * The clock defaults every alarm and timer inherits. A value the user could
 * never choose must not come back out of a hand-edited or restored file, so
 * both writes and reads clamp.
 */
class ClockPrefsTest {

    private fun TestScope.newDataStore(tempDir: Path): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
            produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
        )

    @Test
    fun `a fresh install reads the documented defaults`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        assertThat(prefs.defaults.first()).isEqualTo(ClockDefaults())
    }

    @Test
    fun `every default round-trips`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setSnoozeMinutes(5)
        prefs.setSnoozeLimit(1)
        prefs.setVibrate(false)
        prefs.setVolumeRampSeconds(0)
        prefs.setAlarmRingtoneUri("content://a")
        prefs.setTimerRingtoneUri("content://t")
        prefs.setTimerVibrate(false)
        prefs.setTimerVolumeRampSeconds(25)
        prefs.setDismissChallenge(DismissChallenge.HOLD)
        prefs.setHomeZoneId("Europe/Berlin")
        prefs.setAlarmSilenceAfterMinutes(25)
        prefs.setTimerSilenceAfterMinutes(SilenceAfter.NEVER)
        prefs.setVolumeButtons(VolumeButtonAction.DISMISS)
        prefs.setAutomaticLocalClock(false)

        assertThat(prefs.defaults.first()).isEqualTo(
            ClockDefaults(
                snoozeMinutes = 5,
                snoozeLimit = 1,
                vibrate = false,
                volumeRampSeconds = 0,
                alarmRingtoneUri = "content://a",
                timerRingtoneUri = "content://t",
                timerVibrate = false,
                timerVolumeRampSeconds = 25,
                dismissChallenge = DismissChallenge.HOLD,
                homeZoneId = "Europe/Berlin",
                alarmSilenceAfterMinutes = 25,
                timerSilenceAfterMinutes = SilenceAfter.NEVER,
                volumeButtons = VolumeButtonAction.DISMISS,
                automaticLocalClock = false,
            ),
        )
    }

    @Test
    fun `the defaults do not re-emit when the same value is written again`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.defaults.test {
            assertThat(awaitItem()).isEqualTo(ClockDefaults())

            prefs.setSnoozeMinutes(ClockDefaults().snoozeMinutes)

            expectNoEvents()
            cancel()
        }
    }

    @Test
    fun `show-seconds round-trips without touching the clock defaults`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.defaults.test {
            assertThat(awaitItem()).isEqualTo(ClockDefaults())

            prefs.setWorldClockSeconds(true)
            // A barrier on this same flow: the next item must be this write,
            // so a re-emission caused by the seconds write would come first.
            prefs.setSnoozeMinutes(7)

            assertThat(awaitItem()).isEqualTo(ClockDefaults(snoozeMinutes = 7))
            expectNoEvents()
            cancel()
        }
        assertThat(prefs.worldClockSeconds.first()).isTrue()
    }

    @Test
    fun `the compact home clock round-trips without touching the clock defaults`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        assertThat(prefs.compactHomeClock.first()).isFalse()

        prefs.defaults.test {
            assertThat(awaitItem()).isEqualTo(ClockDefaults())

            prefs.setCompactHomeClock(true)
            // A barrier on this same flow, as for show-seconds above.
            prefs.setSnoozeMinutes(7)

            assertThat(awaitItem()).isEqualTo(ClockDefaults(snoozeMinutes = 7))
            expectNoEvents()
            cancel()
        }
        assertThat(prefs.compactHomeClock.first()).isTrue()
    }

    @Test
    fun `snooze minutes clamp on write`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setSnoozeMinutes(0)
        assertThat(prefs.defaults.first().snoozeMinutes).isEqualTo(1)

        prefs.setSnoozeMinutes(999)
        assertThat(prefs.defaults.first().snoozeMinutes).isEqualTo(60)
    }

    @Test
    fun `a corrupt stored snooze value clamps on read`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.updateData { stored ->
            stored.toMutablePreferences().apply { this[intPreferencesKey("default_snooze_minutes")] = -5 }
        }

        assertThat(prefs.defaults.first().snoozeMinutes).isEqualTo(1)
    }

    @Test
    fun `a corrupt dismiss challenge degrades to none`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.updateData { stored ->
            stored.toMutablePreferences()
                .apply { this[stringPreferencesKey("default_dismiss_challenge")] = "TELEPORT" }
        }

        assertThat(prefs.defaults.first().dismissChallenge).isEqualTo(DismissChallenge.NONE)
    }

    @Test
    fun `a corrupt volume-button setting degrades to changing the volume`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.updateData { stored ->
            stored.toMutablePreferences()
                .apply { this[stringPreferencesKey("volume_buttons_while_ringing")] = "LAUNCH_ROCKET" }
        }

        assertThat(prefs.defaults.first().volumeButtons).isEqualTo(VolumeButtonAction.CONTROL_VOLUME)
    }

    @Test
    fun `a home zone the device no longer knows reads back as absent`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.updateData { stored ->
            stored.toMutablePreferences().apply { this[stringPreferencesKey("home_zone_id")] = "Mars/Phobos" }
        }
        assertThat(prefs.defaults.first().homeZoneId).isNull()

        prefs.setHomeZoneId("  Europe/Berlin  ")
        assertThat(prefs.defaults.first().homeZoneId).isEqualTo("Europe/Berlin")

        prefs.setHomeZoneId(null)
        assertThat(prefs.defaults.first().homeZoneId).isNull()
    }

    @Test
    fun `writing a clock default does not disturb the appearance flows`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.themeMode.test {
            assertThat(awaitItem()).isEqualTo(ThemeMode.SYSTEM)

            prefs.setSnoozeMinutes(5)

            expectNoEvents()
            cancel()
        }
    }

    @Test
    fun `silence after clamps on write and on read`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        prefs.setAlarmSilenceAfterMinutes(999)
        prefs.setTimerSilenceAfterMinutes(-3)
        assertThat(prefs.defaults.first().alarmSilenceAfterMinutes).isEqualTo(SilenceAfter.NEVER)
        assertThat(prefs.defaults.first().timerSilenceAfterMinutes).isEqualTo(SilenceAfter.DEFAULT_MINUTES)

        dataStore.updateData { stored ->
            stored.toMutablePreferences()
                .apply { this[intPreferencesKey("default_alarm_silence_after_minutes")] = 5_000 }
        }
        assertThat(prefs.defaults.first().alarmSilenceAfter).isEqualTo(SilenceAfter.HARD_STOP)
    }
}
