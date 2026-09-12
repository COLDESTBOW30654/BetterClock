package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.timers.TimerRingStateStore
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * §5.10 — 12 cases over a **real** DataStore on a `@TempDir`, as `ClockPrefsTest`
 * does. The presets are sanitised on read as well as on write (D13), and the
 * ring session's anchor is one nullable key whose absence *is* "no session"
 * (D14).
 */
class TimerPrefsTest {

    private val presetsKey = stringPreferencesKey("timer_presets")
    private val soundingSinceKey = "timer_ring_sounding_since_millis"

    /**
     * One store's worth of lifetime, as `SettingsPrefsTest` documents: DataStore
     * keeps a registry of the files it has open and refuses a second store over
     * a live one, so a test that wants to *reopen* a file has to end the first
     * scope first — the way a process ending is what really releases the file.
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

    private suspend fun DataStore<Preferences>.writeRawPresets(raw: String) {
        updateData { it.toMutablePreferences().apply { this[presetsKey] = raw } }
    }

    /** §5.10 #1 */
    @Test
    fun `an absent key means the built-in set`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        assertThat(prefs.timerPresets.first()).isEqualTo(TimerPresets.BUILT_IN)
    }

    /** §5.10 #2 */
    @Test
    fun `an explicitly empty set is the user's choice and is honoured`(@TempDir tempDir: Path) =
        runTest {
            val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

            prefs.setTimerPresets(emptyList())

            assertThat(prefs.timerPresets.first()).isEmpty()
        }

    /** §5.10 #3 */
    @Test
    fun `a written set round-trips`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))

        prefs.setTimerPresets(listOf(90.seconds, 7.minutes))

        assertThat(prefs.timerPresets.first()).containsExactly(90.seconds, 7.minutes).inOrder()
    }

    /** §5.10 #4 */
    @Test
    fun `a hand-edited nonsense value reads as nothing and throws nothing`(@TempDir tempDir: Path) =
        runTest {
            val dataStore = newDataStore(tempDir)
            val prefs = SettingsPrefs(PrefStore(dataStore))

            dataStore.writeRawPresets("nonsense")

            assertThat(prefs.timerPresets.first()).isEmpty()
        }

    /** §5.10 #5 */
    @Test
    fun `a stored entry below the minimum is dropped on read`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.writeRawPresets("${100.milliseconds.inWholeMilliseconds},${1.minutes.inWholeMilliseconds}")

        assertThat(prefs.timerPresets.first()).containsExactly(1.minutes)
    }

    /** §5.10 #6 */
    @Test
    fun `a stored entry above the maximum is dropped, not clamped`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.writeRawPresets("${48.hours.inWholeMilliseconds},${1.minutes.inWholeMilliseconds}")

        assertThat(prefs.timerPresets.first()).containsExactly(1.minutes)
    }

    /** §5.10 #7 */
    @Test
    fun `a stored duplicate reads back once`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.writeRawPresets("300000,300000")

        assertThat(prefs.timerPresets.first()).containsExactly(5.minutes)
    }

    /** §5.10 #8 */
    @Test
    fun `a descending stored list reads back ascending`(@TempDir tempDir: Path) = runTest {
        val dataStore = newDataStore(tempDir)
        val prefs = SettingsPrefs(PrefStore(dataStore))

        dataStore.writeRawPresets("600000,300000,60000")

        assertThat(prefs.timerPresets.first())
            .containsExactly(1.minutes, 5.minutes, 10.minutes)
            .inOrder()
    }

    /** §5.10 #9 */
    @Test
    fun `two presets saved at once cannot swallow each other`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setTimerPresets(emptyList())

        coroutineScope {
            launch { prefs.addTimerPreset(3.minutes) }
            launch { prefs.addTimerPreset(7.minutes) }
        }

        assertThat(prefs.timerPresets.first()).containsExactly(3.minutes, 7.minutes).inOrder()
    }

    /** §5.10 #10 */
    @Test
    fun `removing one preset leaves the rest in order`(@TempDir tempDir: Path) = runTest {
        val prefs = SettingsPrefs(PrefStore(newDataStore(tempDir)))
        prefs.setTimerPresets(listOf(1.minutes, 5.minutes, 10.minutes))

        prefs.removeTimerPreset(5.minutes)

        assertThat(prefs.timerPresets.first()).containsExactly(1.minutes, 10.minutes).inOrder()
    }

    /** §5.10 #11 */
    @Test
    fun `the session anchor survives process death`(@TempDir tempDir: Path) = runTest {
        val firstProcess = newScope()
        val store = TimerRingStateStore(PrefStore(newDataStore(tempDir, firstProcess)))

        store.set(T0)
        val beforeDeath = store.current()

        // The process death: the store's scope dies with the process, and that
        // is also what lets the file be opened again. A dead store cannot be
        // read, so what it saw is captured while it is still alive.
        firstProcess.coroutineContext.job.cancelAndJoin()
        val reborn = TimerRingStateStore(PrefStore(newDataStore(tempDir, newScope())))

        assertThat(beforeDeath to reborn.current()).isEqualTo(T0 to T0)
    }

    /** §5.10 #12 */
    @Test
    fun `closing the session removes the key rather than storing a sentinel`(
        @TempDir tempDir: Path,
    ) = runTest {
        val dataStore = newDataStore(tempDir)
        val store = TimerRingStateStore(PrefStore(dataStore))
        store.set(T0)

        store.set(null)

        assertThat(dataStore.data.first().asMap().keys.map { it.name })
            .doesNotContain(soundingSinceKey)
    }
}
