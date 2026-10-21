package de.jeanlucmakiola.clockula.ui.settings

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.appicon.LauncherIcon
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.testing.FakeDeviceStateReader
import de.jeanlucmakiola.clockula.testing.FakeLauncherIconManager
import de.jeanlucmakiola.clockula.testing.FakeRingtoneCatalog
import de.jeanlucmakiola.clockula.testing.FakeRingtonePreviewer
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.worldClockHarness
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

    private fun TestScope.newViewModel(
        tempDir: Path,
        launcherIcons: FakeLauncherIconManager = FakeLauncherIconManager(),
    ): SettingsViewModel {
        val harness = worldClockHarness(tempDir)
        return SettingsViewModel(
            settings = harness.settings,
            ringtones = FakeRingtoneCatalog(),
            preview = FakeRingtonePreviewer(),
            worldClocks = harness.source,
            deviceState = FakeDeviceStateReader(),
            launcherIcons = launcherIcons,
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
            val icons = FakeLauncherIconManager(LauncherIcon.PLAIN)
            val viewModel = newViewModel(tempDir, icons)
            advanceUntilIdle()
            assertThat(viewModel.launcherIcon.value).isEqualTo(LauncherIcon.PLAIN)

            viewModel.onLauncherIconSelected(LauncherIcon.BLOOM)
            advanceUntilIdle()

            assertThat(icons.icon).isEqualTo(LauncherIcon.BLOOM)
            assertThat(viewModel.launcherIcon.value).isEqualTo(LauncherIcon.BLOOM)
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
        advanceUntilIdle()

        val defaults = (viewModel.state.value as SettingsUiState.Loaded).defaults
        assertThat(defaults.vibrate).isFalse()
        assertThat(defaults.snoozeMinutes).isEqualTo(7)
        assertThat(defaults.snoozeLimit).isEqualTo(2)
        assertThat(defaults.volumeRampSeconds).isEqualTo(30)
        assertThat(defaults.dismissChallenge).isEqualTo(DismissChallenge.MATH)
    }

    @Test
    fun `the world clock's seconds switch writes through, apart from the defaults`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val viewModel = collecting(newViewModel(tempDir))
            advanceUntilIdle()
            val defaultsBefore = (viewModel.state.value as SettingsUiState.Loaded).defaults

            viewModel.onWorldClockSecondsChanged(true)
            advanceUntilIdle()

            val loaded = viewModel.state.value as SettingsUiState.Loaded
            assertThat(loaded.worldClockSeconds).isTrue()
            assertThat(loaded.defaults).isEqualTo(defaultsBefore)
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
