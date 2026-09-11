package de.jeanlucmakiola.clockula.system

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.prefs.BootStateStore
import de.jeanlucmakiola.clockula.data.prefs.SystemPrefs
import de.jeanlucmakiola.clockula.domain.time.BootId
import de.jeanlucmakiola.clockula.testing.FakeBootIdProvider
import de.jeanlucmakiola.clockula.testing.RecordingStopwatchRepository
import de.jeanlucmakiola.clockula.testing.RecordingTimerRepository
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.time.Duration.Companion.hours

/**
 * The gate that runs the reboot repair exactly once per boot, over a real
 * DataStore file so "survives process death" is a real assertion.
 */
class RebootRepairTest {

    private val bootIds = FakeBootIdProvider(BootId(bootCount = 7, approximateBootInstant = T0))
    private val timers = RecordingTimerRepository()
    private val stopwatch = RecordingStopwatchRepository()

    private fun TestScope.bootStateStore(file: File, job: Job = Job()) =
        BootStateStore(PrefStore(prefStore(file, job)))

    private fun TestScope.prefStore(file: File, job: Job) = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
        produceFile = { file },
    )

    private fun repair(bootState: BootStateStore) = RebootRepair(bootIds, bootState, timers, stopwatch)

    private fun Path.prefsFile(): File = resolve("clockula_prefs_test.preferences_pb").toFile()

    @Test
    fun `the very first run ever counts as a new boot and repairs`(@TempDir dir: Path) = runTest {
        val bootState = bootStateStore(dir.prefsFile())

        val repaired = repair(bootState).repairIfRebooted()

        assertThat(repaired).isTrue()
        assertThat(timers.repairCalls).isEqualTo(1)
        assertThat(stopwatch.pauseCalls).isEqualTo(1)
        assertThat(bootState.lastBootId()).isEqualTo(bootIds.bootId)
    }

    @Test
    fun `the same boot repairs nothing`(@TempDir dir: Path) = runTest {
        val bootState = bootStateStore(dir.prefsFile())
        bootState.setLastBootId(bootIds.bootId)

        val repaired = repair(bootState).repairIfRebooted()

        assertThat(repaired).isFalse()
        assertThat(timers.repairCalls).isEqualTo(0)
        assertThat(stopwatch.pauseCalls).isEqualTo(0)
    }

    @Test
    fun `a different boot repairs and stores the new id`(@TempDir dir: Path) = runTest {
        val bootState = bootStateStore(dir.prefsFile())
        bootState.setLastBootId(BootId(bootCount = 6, approximateBootInstant = T0 - 5.hours))

        val repaired = repair(bootState).repairIfRebooted()

        assertThat(repaired).isTrue()
        assertThat(timers.repairCalls).isEqualTo(1)
        assertThat(stopwatch.pauseCalls).isEqualTo(1)
        assertThat(bootState.lastBootId()).isEqualTo(bootIds.bootId)
    }

    @Test
    fun `calling twice in one boot repairs once`(@TempDir dir: Path) = runTest {
        val repair = repair(bootStateStore(dir.prefsFile()))

        val first = repair.repairIfRebooted()
        val second = repair.repairIfRebooted()

        assertThat(listOf(first, second)).containsExactly(true, false).inOrder()
        assertThat(timers.repairCalls).isEqualTo(1)
        assertThat(stopwatch.pauseCalls).isEqualTo(1)
    }

    @Test
    fun `a malformed stored id reads as no known boot and is replaced`(@TempDir dir: Path) = runTest {
        val file = dir.prefsFile()
        val store = PrefStore(prefStore(file, Job()))
        store.set(SystemPrefs.lastBootId, "not-a-boot-id")
        val bootState = BootStateStore(store)

        val repaired = repair(bootState).repairIfRebooted()

        assertThat(repaired).isTrue()
        assertThat(bootState.lastBootId()).isEqualTo(bootIds.bootId)
    }

    @Test
    fun `the gate survives process death, so the repair does not run twice per boot`(@TempDir dir: Path) =
        runTest {
            val file = dir.prefsFile()
            val firstProcess = Job()
            repair(bootStateStore(file, firstProcess)).repairIfRebooted()
            firstProcess.cancel()

            val afterRestart = bootStateStore(file, Job())

            assertThat(afterRestart.lastBootId()).isEqualTo(bootIds.bootId)
            assertThat(repair(afterRestart).repairIfRebooted()).isFalse()
            assertThat(timers.repairCalls).isEqualTo(1)
        }
}
