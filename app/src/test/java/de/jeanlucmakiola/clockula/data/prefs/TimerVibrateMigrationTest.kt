package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.di.createDataStore
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

/**
 * #22's upgrade path, through the store `DataModule` builds: an install from
 * before timers had their own vibration keeps vibrating its timers exactly
 * when it did, and a fresh one starts with it off.
 */
class TimerVibrateMigrationTest {

    private fun TestScope.newScope(): CoroutineScope =
        CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())

    private fun file(tempDir: Path): File = tempDir.resolve("clockula_prefs.preferences_pb").toFile()

    /** The file as a version before #22 left it: no migration, only the keys it knew. */
    private suspend fun TestScope.writeOldInstall(tempDir: Path, alarmVibrate: Boolean?) {
        val scope = newScope()
        PreferenceDataStoreFactory.create(scope = scope, produceFile = { file(tempDir) }).edit { prefs ->
            prefs[stringPreferencesKey("last_boot_id")] = "boot"
            if (alarmVibrate != null) prefs[booleanPreferencesKey("default_vibrate")] = alarmVibrate
        }
        // DataStore refuses a second store over a file a live one holds.
        scope.coroutineContext.job.cancelAndJoin()
    }

    private suspend fun TestScope.openPrefs(tempDir: Path, scope: CoroutineScope = newScope()): SettingsPrefs =
        SettingsPrefs(PrefStore(createDataStore(scope = scope, produceFile = { file(tempDir) })))

    @Test
    fun `a fresh install does not vibrate its timers`(@TempDir tempDir: Path) = runTest {
        val prefs = openPrefs(tempDir)

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
        assertThat(prefs.currentDefaults().vibrate).isTrue()
    }

    @Test
    fun `a fresh install stays off on the next launch, once the store is no longer empty`(
        @TempDir tempDir: Path,
    ) = runTest {
        val firstLaunch = newScope()
        openPrefs(tempDir, firstLaunch).setSnoozeMinutes(7)
        firstLaunch.coroutineContext.job.cancelAndJoin()

        val prefs = openPrefs(tempDir)

        assertThat(prefs.currentDefaults().timerVibrate).isFalse()
    }

    @Test
    fun `an older install with alarm vibration on keeps vibrating its timers`(@TempDir tempDir: Path) = runTest {
        writeOldInstall(tempDir, alarmVibrate = true)

        assertThat(openPrefs(tempDir).currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `an older install that never touched alarm vibration keeps vibrating its timers`(
        @TempDir tempDir: Path,
    ) = runTest {
        writeOldInstall(tempDir, alarmVibrate = null)

        assertThat(openPrefs(tempDir).currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `an older install with alarm vibration off keeps its timers still`(@TempDir tempDir: Path) = runTest {
        writeOldInstall(tempDir, alarmVibrate = false)

        assertThat(openPrefs(tempDir).currentDefaults().timerVibrate).isFalse()
    }

    @Test
    fun `once migrated, the two settings move independently`(@TempDir tempDir: Path) = runTest {
        writeOldInstall(tempDir, alarmVibrate = true)
        val prefs = openPrefs(tempDir)

        prefs.setVibrate(false)

        assertThat(prefs.currentDefaults().timerVibrate).isTrue()
    }

    @Test
    fun `a choice the user made is never overwritten`(@TempDir tempDir: Path) = runTest {
        val firstLaunch = newScope()
        openPrefs(tempDir, firstLaunch).setTimerVibrate(true)
        firstLaunch.coroutineContext.job.cancelAndJoin()

        assertThat(openPrefs(tempDir).currentDefaults().timerVibrate).isTrue()
    }
}
