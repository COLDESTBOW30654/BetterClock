package de.jeanlucmakiola.clockula.data.di

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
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
import java.io.File
import java.nio.file.Path

/**
 * The store as `DataModule` builds it. The preference file feeds the theme
 * before the first frame, so an unreadable one must degrade to defaults rather
 * than throw `CorruptionException` out of every launch.
 */
class DataModuleTest {

    private fun TestScope.newStore(file: File) = createDataStore(
        scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
        produceFile = { file },
        isFreshInstall = { false },
    )

    @Test
    fun `a corrupted preference file reads back as the defaults`(@TempDir tempDir: Path) = runTest {
        val file = tempDir.resolve("clockula_prefs.preferences_pb").toFile()
        file.writeBytes(byteArrayOf(0x07, 0x2A, 0x13, 0x37, 0x00, 0x42))

        val prefs = SettingsPrefs(PrefStore(newStore(file)))

        assertThat(prefs.themeMode.first()).isEqualTo(ThemeMode.SYSTEM)
        assertThat(prefs.dynamicColor.first()).isTrue()
    }

    @Test
    fun `the store is writable again after replacing a corrupted file`(@TempDir tempDir: Path) = runTest {
        val file = tempDir.resolve("clockula_prefs.preferences_pb").toFile()
        file.writeBytes(byteArrayOf(0x07, 0x2A, 0x13, 0x37, 0x00, 0x42))
        val prefs = SettingsPrefs(PrefStore(newStore(file)))

        prefs.setThemeMode(ThemeMode.DARK)

        assertThat(prefs.themeMode.first()).isEqualTo(ThemeMode.DARK)
        // ...and the replacement is a real file, so the next launch reads it back.
        assertThat(file.length()).isGreaterThan(0L)
    }
}
