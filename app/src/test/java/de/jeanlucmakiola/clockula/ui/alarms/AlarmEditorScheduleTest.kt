package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.testing.AlarmEngineHarness
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.FakeRingtoneCatalog
import de.jeanlucmakiola.clockula.testing.FakeRingtonePreviewer
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.Registration
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.DayOfWeek
import java.time.LocalDate

/** The editor's date and pause controls (#21), over the real engine. */
class AlarmEditorScheduleTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val fiveToday = instantAt(BERLIN, "2026-06-10T05:00")
    private val today = LocalDate.of(2026, 6, 10)
    private val june18 = LocalDate.of(2026, 6, 18)

    private fun TestScope.editor(harness: AlarmEngineHarness) = AlarmEditorViewModel(
        savedStateHandle = SavedStateHandle(mapOf(AlarmRoutes.ARG_ALARM_ID to 1L)),
        alarms = harness.alarms,
        settings = harness.settings,
        engine = harness.engine,
        ringtones = FakeRingtoneCatalog(),
        preview = FakeRingtonePreviewer(),
        announcer = AlarmSetAnnouncer(harness.engine, harness.wallClock, FakeElapsedRealtimeClock(), appScope = this),
        undo = AlarmUndo(FakeElapsedRealtimeClock()),
        wallClock = harness.wallClock,
        zones = harness.zones,
        holidays = harness.holidays,
        appScope = this,
    )

    private fun AlarmEditorViewModel.editing(): AlarmEditorUiState.Editing =
        state.value as AlarmEditorUiState.Editing

    private suspend fun AlarmEngineHarness.given(alarm: Alarm) {
        alarmDao.insert(AlarmMapper.toEntity(alarm))
    }

    private suspend fun AlarmEngineHarness.stored(): Alarm = alarms.find(1L)!!

    @Test
    fun `scheduling a date stores it and registers the alarm for that day`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.given(alarmAt(hour = 7))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onScheduledDateChosen(june18)
            advanceUntilIdle()

            assertThat(harness.stored().scheduledDate).isEqualTo(june18)
            assertThat(viewModel.editing().scheduledDate).isEqualTo(june18)
            assertThat(harness.scheduler.next)
                .isEqualTo(Registration(offsetInstant("2026-06-18T07:00+02:00"), 1L))
        }

    @Test
    fun `removing the date makes it a plain one-shot again`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7).copy(scheduledDate = june18))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onScheduledDateChosen(null)
        advanceUntilIdle()

        assertThat(harness.stored().scheduledDate).isNull()
        assertThat(harness.scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-10T07:00+02:00"), 1L))
    }

    @Test
    fun `a date whose time has already gone by is refused`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T08:00"))
        harness.given(alarmAt(hour = 7))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onScheduledDateChosen(today)
        viewModel.onScheduledDateChosen(LocalDate.of(2026, 6, 1))
        advanceUntilIdle()

        assertThat(harness.stored().scheduledDate).isNull()
        assertThat(viewModel.editing().earliestScheduleDate).isEqualTo(LocalDate.of(2026, 6, 11))
    }

    @Test
    fun `the earliest schedulable date is today while the time is still ahead`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.given(alarmAt(hour = 7))
            val viewModel = editor(harness)
            advanceUntilIdle()

            assertThat(viewModel.editing().earliestScheduleDate).isEqualTo(today)
            assertThat(viewModel.editing().today).isEqualTo(today)
        }

    @Test
    fun `picking a repeat day clears the date`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7).copy(scheduledDate = june18))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onDayToggled(DayOfWeek.MONDAY)
        advanceUntilIdle()

        assertThat(harness.stored().scheduledDate).isNull()
        assertThat(harness.stored().repeatDays).isEqualTo(RepeatDays.of(DayOfWeek.MONDAY))
    }

    @Test
    fun `clearing the last repeat day ends the pause`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        val pause = PauseRange(today, june18)
        harness.given(alarmAt(hour = 7, repeatDays = RepeatDays.of(DayOfWeek.MONDAY)).copy(pause = pause))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onDayToggled(DayOfWeek.MONDAY)
        advanceUntilIdle()

        assertThat(harness.stored().pause).isNull()
    }

    @Test
    fun `moving the time earlier than now drops today's date`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7).copy(scheduledDate = today))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onTimePicked(4, 30)
        advanceUntilIdle()

        assertThat(harness.stored().scheduledDate).isNull()
    }

    @Test
    fun `moving the time keeps a date still ahead`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7).copy(scheduledDate = june18))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onTimePicked(4, 30)
        advanceUntilIdle()

        assertThat(harness.stored().scheduledDate).isEqualTo(june18)
    }

    @Test
    fun `pausing a repeating alarm stores the pause and moves its next ring past it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.given(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onPauseChosen(PauseRange(today, LocalDate.of(2026, 6, 12)))
            advanceUntilIdle()

            assertThat(viewModel.editing().pause).isEqualTo(PauseRange(today, LocalDate.of(2026, 6, 12)))
            assertThat(harness.scheduler.next)
                .isEqualTo(Registration(offsetInstant("2026-06-13T07:00+02:00"), 1L))
        }

    @Test
    fun `ending a pause rings the alarm again at once`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY).copy(pause = PauseRange(today, june18)))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onPauseChosen(null)
        advanceUntilIdle()

        assertThat(harness.stored().pause).isNull()
        assertThat(harness.scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-10T07:00+02:00"), 1L))
    }

    @Test
    fun `a one-shot alarm cannot be paused`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onPauseChosen(PauseRange(today, june18))
        advanceUntilIdle()

        assertThat(harness.stored().pause).isNull()
    }

    @Test
    fun `a repeating alarm cannot be scheduled on a date`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7, repeatDays = RepeatDays.WEEKDAYS))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onScheduledDateChosen(june18)
        advanceUntilIdle()

        assertThat(harness.stored().scheduledDate).isNull()
    }

    @Test
    fun `removing a pause re-arms a pending skip on the next ring, not the one after the old pause`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(
            alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true)
                .copy(pause = PauseRange(today, LocalDate.of(2026, 6, 14))),
        )
        harness.engine.reschedule()
        assertThat(harness.scheduler.next?.fireAt).isEqualTo(offsetInstant("2026-06-16T07:00+02:00"))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onPauseChosen(null)
        advanceUntilIdle()

        // Today's 07:00 is the one skipped; tomorrow's rings.
        assertThat(harness.scheduler.next?.fireAt).isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))
        assertThat(harness.stored().skipNextOccurrence).isTrue()
    }

    @Test
    fun `adding a pause over the skipped day moves the skip to the first ring after the pause`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true))
        harness.engine.reschedule()
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onPauseChosen(PauseRange(today, LocalDate.of(2026, 6, 12)))
        advanceUntilIdle()

        assertThat(harness.scheduler.next?.fireAt).isEqualTo(offsetInstant("2026-06-14T07:00+02:00"))
    }

    @Test
    fun `moving the time re-arms a pending skip, so the skipped day stays quiet at the new time`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.given(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true))
        harness.engine.reschedule()
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onTimePicked(8, 0)
        advanceUntilIdle()

        assertThat(harness.scheduler.next?.fireAt).isEqualTo(offsetInstant("2026-06-11T08:00+02:00"))
    }

    @Test
    fun `scheduling a date on a switched-off alarm switches it on`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.given(alarmAt(hour = 7, enabled = false))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onScheduledDateChosen(june18)
            advanceUntilIdle()

            assertThat(harness.stored().enabled).isTrue()
            assertThat(harness.scheduler.next)
                .isEqualTo(Registration(offsetInstant("2026-06-18T07:00+02:00"), 1L))
        }
}
