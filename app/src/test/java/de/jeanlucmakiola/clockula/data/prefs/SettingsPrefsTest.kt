package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.floret.prefs.Appearance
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
                    timerVibrate = true,
                    timerVolumeRampSeconds = 99,
                ),
                timerPresets = listOf(5.minutes, 1.minutes, 5.minutes),
            ),
        )

        assertThat(prefs.themeMode.first()).isEqualTo(ThemeMode.DARK)
        assertThat(prefs.dynamicColor.first()).isFalse()
        assertThat(prefs.currentDefaults().snoozeMinutes).isEqualTo(60)
        assertThat(prefs.currentDefaults().volumeRampSeconds).isEqualTo(60)
        assertThat(prefs.currentDefaults().alarmRingtoneUri).isNull()
        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
        assertThat(prefs.currentDefaults().timerVolumeRampSeconds).isEqualTo(60)
        assertThat(prefs.timerPresets.first()).containsExactly(1.minutes, 5.minutes).inOrder()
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
    fun `an unsettled timer vibration follows the alarm default, as timers did before`(
        @TempDir tempDir: Path,
    ) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setVibrate(false)
        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
        prefs.setVibrate(true)
        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `a fresh install settles timer vibration off`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.settleTimerVibrate(freshInstall = { true })

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
        assertThat(prefs.currentDefaults().vibrate).isTrue()
    }

    @Test
    fun `an older install settles timer vibration from the alarm default`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setVibrate(false)

        prefs.settleTimerVibrate(freshInstall = { false })
        // Settled, so the two now move apart.
        prefs.setVibrate(true)

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
    }

    @Test
    fun `an older install that never touched alarm vibration keeps vibrating its timers`(
        @TempDir tempDir: Path,
    ) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setSnoozeMinutes(7)

        prefs.settleTimerVibrate(freshInstall = { false })
        prefs.setVibrate(false)

        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `an updated install with an empty store is not taken for fresh`(@TempDir tempDir: Path) = runTest {
        // A store replaced after corruption, or never written: empty, but not new.
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.settleTimerVibrate(freshInstall = { false })

        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `a new package with a restored store is not taken for fresh`(@TempDir tempDir: Path) = runTest {
        // Auto Backup restored the old device's store, boot id and all.
        val store = PrefStore(newDataStore(tempDir))
        val prefs = SettingsPrefs(store)
        store.set(SystemPrefs.lastBootId, "old-device-boot")

        prefs.settleTimerVibrate(freshInstall = { true })

        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `a fresh install is still fresh when the UI wrote the store first`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.markNotificationPermissionAsked()

        prefs.settleTimerVibrate(freshInstall = { true })

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
    }

    @Test
    fun `once settled, the package is not asked again`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.settleTimerVibrate(freshInstall = { true })

        prefs.settleTimerVibrate(freshInstall = { error("asked again") })

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
    }

    @Test
    fun `settling never overwrites a choice`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setTimerVibrate(true)

        prefs.settleTimerVibrate(freshInstall = { true })

        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `a garbled timer vibration reads as unsettled`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))
        dataStore.updateData { stored ->
            stored.toMutablePreferences().apply { this[stringPreferencesKey("default_timer_vibrate")] = "maybe" }
        }

        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `a garbled timer vibration is settled like an absent one`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))
        prefs.setVibrate(false)
        dataStore.updateData { stored ->
            stored.toMutablePreferences().apply { this[stringPreferencesKey("default_timer_vibrate")] = "maybe" }
        }

        prefs.settleTimerVibrate(freshInstall = { false })
        prefs.setVibrate(true)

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
