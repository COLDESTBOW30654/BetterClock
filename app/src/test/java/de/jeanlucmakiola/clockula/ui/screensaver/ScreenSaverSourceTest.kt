package de.jeanlucmakiola.clockula.ui.screensaver

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverDrift
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverSettings
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import de.jeanlucmakiola.clockula.domain.time.ClockChanges
import de.jeanlucmakiola.clockula.domain.time.HourFormat
import de.jeanlucmakiola.clockula.testing.AlarmEngineHarness
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.NEW_YORK
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.instantAt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/**
 * Issue #25: the screen saver's source over the **real** alarm engine and a
 * real DataStore. It wakes on the minute and on a clock change, and nowhere
 * else, so every test drives the scheduler by hand rather than letting it
 * run to idle: an idle scheduler would skip through minute after minute of
 * virtual time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScreenSaverSourceTest {

    private class FakeClockChanges : ClockChanges {
        val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override fun changes(): Flow<Unit> = events
    }

    private class FakeHourFormat(var is24: Boolean = true) : HourFormat {
        override fun is24Hour(): Boolean = is24
    }

    private class Fixture(val harness: AlarmEngineHarness) {
        val changes = FakeClockChanges()
        val hourFormat = FakeHourFormat()
        val source = ScreenSaverSource(
            settings = harness.settings,
            alarmEngine = harness.engine,
            wallClock = harness.wallClock,
            zones = harness.zones,
            clockChanges = changes,
            hourFormat = hourFormat,
        )
        val states = mutableListOf<ScreenSaverUiState>()
    }

    /** Wednesday 10 June 2026, half a minute past five in Berlin. */
    private val start = instantAt(BERLIN, "2026-06-10T05:00:30")

    private fun TestScope.collecting(tempDir: Path): Fixture {
        val fixture = Fixture(alarmEngineHarness(tempDir, now = start))
        backgroundScope.launch { fixture.source.state().toList(fixture.states) }
        runCurrent()
        return fixture
    }

    @Test
    fun `the first frame is the current minute, the settings and the next alarm`(@TempDir tempDir: Path) = runTest {
        val fixture = collecting(tempDir)
        fixture.harness.givenAlarm(id = 1L, hour = 7, minute = 15, label = "Up")
        runCurrent()

        val state = fixture.states.last()
        assertThat(state.time).isEqualTo(LocalDateTime.parse("2026-06-10T05:00"))
        assertThat(state.settings).isEqualTo(ScreenSaverSettings())
        assertThat(state.use24Hour).isTrue()
        assertThat(state.position).isEqualTo(ScreenSaverDrift.positionAt(start))
        assertThat(state.nextAlarm.hasAlarm).isTrue()
        assertThat(state.nextAlarm.hour).isEqualTo(7)
        assertThat(state.nextAlarm.minute).isEqualTo(15)
        assertThat(state.nextAlarm.dayOfWeek).isEqualTo(DayOfWeek.WEDNESDAY)
        assertThat(state.nextAlarm.label).isEqualTo("Up")
    }

    @Test
    fun `no alarm reads as no alarm`(@TempDir tempDir: Path) = runTest {
        val fixture = collecting(tempDir)

        assertThat(fixture.states.last().nextAlarm.hasAlarm).isFalse()
    }

    @Test
    fun `it sleeps until the minute changes, then moves on to it`(@TempDir tempDir: Path) = runTest {
        val fixture = collecting(tempDir)
        val before = fixture.states.size

        fixture.harness.wallClock.instant = start + 29.seconds
        advanceTimeBy(29.seconds)
        runCurrent()
        assertThat(fixture.states).hasSize(before)

        fixture.harness.wallClock.instant = start + 30.seconds
        advanceTimeBy(1.seconds)
        runCurrent()
        assertThat(fixture.states.last().time).isEqualTo(LocalDateTime.parse("2026-06-10T05:01"))
        assertThat(fixture.states.last().position).isEqualTo(ScreenSaverDrift.positionAt(start + 30.seconds))
    }

    @Test
    fun `a clock change is picked up at once, not at the next minute`(@TempDir tempDir: Path) = runTest {
        val fixture = collecting(tempDir)

        fixture.harness.zones.zone = NEW_YORK
        fixture.hourFormat.is24 = false
        fixture.changes.events.tryEmit(Unit)
        runCurrent()

        // 05:00 in Berlin is 23:00 the evening before in New York.
        assertThat(fixture.states.last().time).isEqualTo(LocalDateTime.parse("2026-06-09T23:00"))
        assertThat(fixture.states.last().use24Hour).isFalse()
    }

    @Test
    fun `a settings change redraws without waiting for the minute`(@TempDir tempDir: Path) = runTest {
        val fixture = collecting(tempDir)

        fixture.harness.settings.setScreenSaverStyle(ScreenSaverStyle.ANALOG)
        fixture.harness.settings.setScreenSaverNightMode(true)
        runCurrent()

        assertThat(fixture.states.last().settings)
            .isEqualTo(ScreenSaverSettings(ScreenSaverStyle.ANALOG, nightMode = true))
    }
}
