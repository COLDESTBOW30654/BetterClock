package de.jeanlucmakiola.clockula.bedtime

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeBedtimeMode
import de.jeanlucmakiola.clockula.testing.FakeBedtimeNotifier
import de.jeanlucmakiola.clockula.testing.FakeBedtimeScheduler
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import de.jeanlucmakiola.clockula.testing.FakeZoneProvider
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Instant

/**
 * [BedtimeEngine] over a real DataStore and fake seams: the slot is always
 * armed for the next event, the rule follows the switch and the access, and a
 * reminder fire never touches the mode.
 */
class BedtimeEngineTest {

    private class Harness(scope: TestScope, tempDir: Path, now: Instant, access: Boolean) {
        val wallClock = FakeWallClock(now)
        val scheduler = FakeBedtimeScheduler()
        val mode = FakeBedtimeMode(access = access)
        val notifier = FakeBedtimeNotifier()
        val settings = SettingsPrefs(
            PrefStore(
                PreferenceDataStoreFactory.create(
                    scope = CoroutineScope(UnconfinedTestDispatcher(scope.testScheduler) + Job()),
                    produceFile = { tempDir.resolve("bedtime_test.preferences_pb").toFile() },
                ),
            ),
        )
        val engine = BedtimeEngine(settings, scheduler, mode, notifier, wallClock, FakeZoneProvider(BERLIN))
    }

    private fun TestScope.harness(
        tempDir: Path,
        now: Instant = instantAt(BERLIN, "2026-06-10T12:00"),
        access: Boolean = true,
    ) = Harness(this, tempDir, now, access)

    private val nightly: (BedtimeSettings) -> BedtimeSettings = {
        it.copy(enabled = true, bedtime = TimeOfDay(23, 0), wakeTime = TimeOfDay(7, 0))
    }

    @Test
    fun `turning bedtime on creates the rule and arms the slot for bedtime`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)

        h.engine.update(nightly)

        assertThat(h.mode.rule?.enabled).isTrue()
        assertThat(h.mode.on).isFalse()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-10T23:00+02:00"))
    }

    @Test
    fun `turning it on during the night starts the mode at once`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T23:30"))

        h.engine.update(nightly)

        assertThat(h.mode.on).isTrue()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))
    }

    @Test
    fun `the bedtime and wake-up fires switch the mode`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)

        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T23:00")
        h.engine.onSlotFired()
        assertThat(h.mode.on).isTrue()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))

        h.wallClock.instant = instantAt(BERLIN, "2026-06-11T07:00")
        h.engine.onSlotFired()
        assertThat(h.mode.on).isFalse()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-11T23:00+02:00"))
    }

    @Test
    fun `a reminder fire posts the reminder and leaves the mode alone`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update { nightly(it).copy(reminderMinutes = 30) }
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-10T22:30+02:00"))
        // Switched on by hand from the system's Modes page.
        h.mode.on = true

        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T22:30")
        h.engine.onSlotFired()

        assertThat(h.notifier.reminders).containsExactly(offsetInstant("2026-06-10T23:00+02:00") to 30)
        assertThat(h.mode.on).isTrue()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-10T23:00+02:00"))

        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T23:00")
        h.engine.onSlotFired()
        assertThat(h.notifier.showing).isFalse()
    }

    @Test
    fun `turning bedtime off removes the rule and disarms the slot`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T23:30"))
        h.engine.update(nightly)
        assertThat(h.mode.on).isTrue()

        h.engine.update { it.copy(enabled = false) }

        assertThat(h.mode.rule).isNull()
        assertThat(h.mode.on).isFalse()
        assertThat(h.scheduler.armedAt).isNull()
    }

    @Test
    fun `without access the reminder still runs and no rule is made`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, access = false)

        h.engine.update { nightly(it).copy(reminderMinutes = 15) }

        assertThat(h.mode.rule).isNull()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-10T22:45+02:00"))
    }

    @Test
    fun `granting access later creates the rule in the current state`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-11T01:00"), access = false)
        h.engine.update(nightly)

        h.mode.access = true
        h.engine.resync(refreshRule = true)

        assertThat(h.mode.rule).isNotNull()
        assertThat(h.mode.on).isTrue()
    }

    @Test
    fun `an edit rewrites the rule, a plain resync does not`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)

        h.engine.resync()
        assertThat(h.mode.refreshes).isEqualTo(0)

        h.engine.update { it.copy(effects = it.effects.copy(grayscale = false)) }
        assertThat(h.mode.refreshes).isEqualTo(1)
        assertThat(h.mode.rule?.effects?.grayscale).isFalse()
    }

    @Test
    fun `a resync with no boundary crossed leaves a hand-switched mode alone`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)
        // Switched on by hand in the afternoon, then the slot lost to a force stop.
        h.mode.on = true
        h.scheduler.cancel()

        h.engine.resync()

        assertThat(h.mode.on).isTrue()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-10T23:00+02:00"))
    }

    @Test
    fun `a reminder fire that also ends a window turns the mode off`(@TempDir tempDir: Path) = runTest {
        // A 23.5-hour window whose end falls inside the next one's reminder lead.
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T08:00"))
        h.engine.update {
            it.copy(enabled = true, bedtime = TimeOfDay(7, 30), wakeTime = TimeOfDay(7, 0), reminderMinutes = 30)
        }
        assertThat(h.mode.on).isTrue()

        h.wallClock.instant = instantAt(BERLIN, "2026-06-11T07:00")
        h.engine.onSlotFired()

        assertThat(h.mode.on).isFalse()
        assertThat(h.notifier.reminders).hasSize(1)
    }

    @Test
    fun `a reminder the schedule moved away from is withdrawn`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update { nightly(it).copy(reminderMinutes = 30) }
        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T22:30")
        h.engine.onSlotFired()
        assertThat(h.notifier.showing).isTrue()

        h.engine.update { it.copy(bedtime = TimeOfDay(23, 59)) }

        assertThat(h.notifier.showing).isFalse()
    }

    @Test
    fun `a rule recreated during the night is switched on`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T23:30"))
        h.engine.update(nightly)
        // Deleted in the system's settings, then the app is launched.
        h.mode.rule = null
        h.mode.on = false

        h.engine.resync()

        assertThat(h.mode.rule).isNotNull()
        assertThat(h.mode.on).isTrue()
    }

    @Test
    fun `a late reminder says how long is actually left`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update { nightly(it).copy(reminderMinutes = 60) }

        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T22:41")
        h.engine.onSlotFired()

        assertThat(h.notifier.reminders.single().second).isEqualTo(19)
    }

    @Test
    fun `an edit that cannot move a boundary leaves a hand-switched mode alone`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T23:30"))
        h.engine.update(nightly)
        // Switched off by hand for tonight.
        h.mode.on = false

        h.engine.update { it.copy(reminderMinutes = 30) }

        assertThat(h.mode.on).isFalse()
    }

    @Test
    fun `an effect edit at night re-asserts the mode`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T23:30"))
        h.engine.update(nightly)
        // As if rewriting the rule reset its state.
        h.mode.on = false

        h.engine.update { it.copy(effects = it.effects.copy(grayscale = false)) }

        assertThat(h.mode.on).isTrue()
    }

    @Test
    fun `a removal refused in the daytime is retried by the next pass`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)
        h.mode.refuseRemoval = true
        h.engine.update { it.copy(enabled = false) }
        assertThat(h.mode.rule).isNotNull()

        h.mode.refuseRemoval = false
        h.engine.resync()

        assertThat(h.mode.rule).isNull()
    }

    @Test
    fun `a refused removal at night keeps a retry slot`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T23:30"))
        h.engine.update(nightly)
        h.mode.refuseRemoval = true

        h.engine.update { it.copy(enabled = false) }

        assertThat(h.scheduler.armedAt).isEqualTo(instantAt(BERLIN, "2026-06-10T23:45"))
        h.mode.refuseRemoval = false
        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T23:45")
        h.engine.onSlotFired()
        assertThat(h.mode.rule).isNull()
        assertThat(h.scheduler.armedAt).isNull()
    }

    @Test
    fun `a refused state change is retried by the next pass`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)
        h.mode.refuseState = true
        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T23:00")
        h.engine.onSlotFired()
        assertThat(h.mode.on).isFalse()

        h.mode.refuseState = false
        h.engine.resync()

        assertThat(h.mode.on).isTrue()
    }

    @Test
    fun `a refused rule rewrite is retried by the next pass`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)
        h.mode.refuseUpdate = true
        h.engine.update { it.copy(effects = it.effects.copy(grayscale = false)) }
        assertThat(h.mode.rule?.effects?.grayscale).isTrue()

        h.mode.refuseUpdate = false
        h.engine.resync()

        assertThat(h.mode.rule?.effects?.grayscale).isFalse()
    }

    @Test
    fun `a refused state change arms a retry and does not hide the next boundary`(@TempDir tempDir: Path) =
        runTest {
            val h = harness(tempDir)
            h.engine.update(nightly)
            h.mode.refuseState = true

            h.wallClock.instant = instantAt(BERLIN, "2026-06-10T23:00")
            h.engine.onSlotFired()

            assertThat(h.mode.on).isFalse()
            assertThat(h.scheduler.armedAt).isEqualTo(instantAt(BERLIN, "2026-06-10T23:15"))

            h.mode.refuseState = false
            h.wallClock.instant = instantAt(BERLIN, "2026-06-10T23:15")
            h.engine.onSlotFired()
            assertThat(h.mode.on).isTrue()
            assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))
        }

    @Test
    fun `only the wake-up that ends the mode is urgent`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)
        assertThat(h.scheduler.urgent).isFalse()

        h.wallClock.instant = instantAt(BERLIN, "2026-06-10T23:00")
        h.engine.onSlotFired()

        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))
        assertThat(h.scheduler.urgent).isTrue()
    }

    @Test
    fun `changing only the reminder does not rewrite the rule`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir)
        h.engine.update(nightly)

        h.engine.update { it.copy(reminderMinutes = 45) }

        assertThat(h.mode.refreshes).isEqualTo(0)
    }

    @Test
    fun `a missed wake-up fire is caught up by the next resync`(@TempDir tempDir: Path) = runTest {
        val h = harness(tempDir, now = instantAt(BERLIN, "2026-06-10T23:30"))
        h.engine.update(nightly)

        // A reboot through the wake-up time.
        h.wallClock.instant = instantAt(BERLIN, "2026-06-11T09:00")
        h.engine.resync()

        assertThat(h.mode.on).isFalse()
        assertThat(h.scheduler.armedAt).isEqualTo(offsetInstant("2026-06-11T23:00+02:00"))
    }
}
