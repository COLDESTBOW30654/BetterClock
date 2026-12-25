package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.RingtoneOption
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.testing.AlarmEngineHarness
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.FakeRingtoneCatalog
import de.jeanlucmakiola.clockula.testing.FakeRingtonePreviewer
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.PreviewEvent
import de.jeanlucmakiola.clockula.ui.common.RingtoneChoice
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.DayOfWeek
import kotlin.time.Duration.Companion.hours

/**
 * The editor over the **real** alarm engine: every control writes at once
 * (M5 D22), a write is a transactional read-modify-write so a concurrent engine
 * write is not clobbered (D25), and a *ringing* alarm is silenced before it is
 * deleted (D11).
 */
class AlarmEditorViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val catalog = FakeRingtoneCatalog()
    private val previewer = FakeRingtonePreviewer()

    private val fiveToday = instantAt(BERLIN, "2026-06-10T05:00")
    private val sevenToday = offsetInstant("2026-06-10T07:00+02:00")
    private val sevenTomorrow = offsetInstant("2026-06-11T07:00+02:00")

    private val elapsed = FakeElapsedRealtimeClock()

    private fun TestScope.announcer(harness: AlarmEngineHarness) =
        AlarmSetAnnouncer(harness.engine, harness.wallClock, elapsed, appScope = this)

    private fun TestScope.editor(
        harness: AlarmEngineHarness,
        alarmId: Long = 1L,
        announcer: AlarmSetAnnouncer = announcer(harness),
        undo: AlarmUndo = AlarmUndo(FakeElapsedRealtimeClock()),
    ) =
        AlarmEditorViewModel(
            savedStateHandle = SavedStateHandle(mapOf(AlarmRoutes.ARG_ALARM_ID to alarmId)),
            alarms = harness.alarms,
            settings = harness.settings,
            engine = harness.engine,
            ringtones = catalog,
            preview = previewer,
            announcer = announcer,
            wallClock = harness.wallClock,
            zones = harness.zones,
            undo = undo,
            holidays = harness.holidays,
            appScope = this,
        )

    private fun AlarmEditorViewModel.editing(): AlarmEditorUiState.Editing =
        state.value as AlarmEditorUiState.Editing

    private suspend fun AlarmEngineHarness.givenAlarmWith(
        id: Long = 1L,
        hour: Int = 7,
        minute: Int = 0,
        repeatDays: RepeatDays = RepeatDays.NONE,
        label: String = "Gym",
        ringtoneUri: String? = null,
        vibrate: Boolean? = null,
        snoozeMinutes: Int? = null,
    ) {
        val alarm = alarmAt(id = id, hour = hour, minute = minute, repeatDays = repeatDays, label = label)
            .copy(ringtoneUri = ringtoneUri, vibrate = vibrate, snoozeMinutes = snoozeMinutes)
        alarmDao.insert(AlarmMapper.toEntity(alarm))
    }

    // --- loading ---

    @Test
    fun `an id no alarm has is already gone`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)

        val viewModel = editor(harness, alarmId = 404L)
        advanceUntilIdle()

        assertThat(viewModel.state.value).isEqualTo(AlarmEditorUiState.Gone)
    }

    @Test
    fun `a stored alarm arrives with its own fields`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(hour = 7, minute = 5, label = "Gym", repeatDays = RepeatDays.WEEKDAYS)

        val viewModel = editor(harness)
        advanceUntilIdle()

        val editing = viewModel.editing()
        assertThat(listOf(editing.time, editing.label, editing.repeatDays, editing.skipNextOccurrence))
            .containsExactly(TimeOfDay(7, 5), "Gym", RepeatDays.WEEKDAYS, false)
            .inOrder()
    }

    @Test
    fun `an alarm with no overrides inherits every one of them`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith()

            val viewModel = editor(harness)
            advanceUntilIdle()

            val editing = viewModel.editing()
            assertThat(
                listOf(
                    editing.vibrate,
                    editing.snoozeMinutes,
                    editing.snoozeLimit,
                    editing.volumeRampSeconds,
                    editing.dismissChallenge,
                ),
            ).containsExactly(
                OverrideValue(true, inherited = true),
                OverrideValue(10, inherited = true),
                OverrideValue(3, inherited = true),
                OverrideValue(15, inherited = true),
                OverrideValue(DismissChallenge.NONE, inherited = true),
            ).inOrder()
        }

    @Test
    fun `one stored override leaves the others inherited`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(snoozeMinutes = 7)

            val viewModel = editor(harness)
            advanceUntilIdle()

            val editing = viewModel.editing()
            assertThat(editing.snoozeMinutes to editing.snoozeLimit)
                .isEqualTo(OverrideValue(7, inherited = false) to OverrideValue(3, inherited = true))
        }

    // --- time and repeat ---

    @Test
    fun `picking a time stores it and moves the registration`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onTimePicked(6, 45)
            advanceUntilIdle()

            val stored = harness.alarmDao.stored.single()
            assertThat(TimeOfDay(stored.hour, stored.minute) to harness.scheduler.next?.fireAt)
                .isEqualTo(TimeOfDay(6, 45) to offsetInstant("2026-06-10T06:45+02:00"))
        }

    @Test
    fun `an out-of-range time is clamped, never thrown`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onTimePicked(31, 99)
            advanceUntilIdle()

            val stored = harness.alarmDao.stored.single()
            assertThat(TimeOfDay(stored.hour, stored.minute)).isEqualTo(TimeOfDay(23, 59))
        }

    @Test
    fun `toggling a day adds it and toggling again removes it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onDayToggled(DayOfWeek.TUESDAY)
            advanceUntilIdle()
            val afterOn = viewModel.editing().repeatDays
            viewModel.onDayToggled(DayOfWeek.TUESDAY)
            advanceUntilIdle()

            assertThat((DayOfWeek.TUESDAY in afterOn) to (DayOfWeek.TUESDAY in viewModel.editing().repeatDays))
                .isEqualTo(true to false)
        }

    @Test
    fun `clearing the last repeat day makes skipping impossible`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(repeatDays = RepeatDays.of(DayOfWeek.TUESDAY))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onDayToggled(DayOfWeek.TUESDAY)
            advanceUntilIdle()

            val editing = viewModel.editing()
            assertThat(editing.repeatDays to editing.canSkipNext).isEqualTo(RepeatDays.NONE to false)
        }

    @Test
    fun `clearing the last repeat day disarms the skip instead of disabling the alarm`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(hour = 7, repeatDays = RepeatDays.of(DayOfWeek.TUESDAY))
        val viewModel = editor(harness)
        advanceUntilIdle()
        viewModel.onSkipNextChanged(true)
        advanceUntilIdle()
        check(harness.alarmDao.stored.single().skipNextOccurrence)

        viewModel.onDayToggled(DayOfWeek.TUESDAY)
        advanceUntilIdle()

        // A skip left armed on a mask that no longer repeats makes the resolver
        // disable the alarm — silently, because `canSkipNext` has just hidden
        // the control that would explain it.
        val stored = harness.alarmDao.stored.single()
        assertThat(listOf(stored.enabled, stored.skipNextOccurrence, stored.repeatDays))
            .containsExactly(true, false, RepeatDays.NONE.mask)
            .inOrder()
    }

    @Test
    fun `adding a repeat day makes skipping possible`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()
            check(!viewModel.editing().canSkipNext)

            viewModel.onDayToggled(DayOfWeek.TUESDAY)
            advanceUntilIdle()

            assertThat(viewModel.editing().canSkipNext).isTrue()
        }

    // --- "Alarm in …" (#19) ---

    private suspend fun AlarmEditorViewModel.countdown() = alarmSetNotice.first()?.countdown

    @Test
    fun `picking a time says how long until it rings`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onTimePicked(6, 45)
            advanceUntilIdle()

            assertThat(viewModel.countdown()).isEqualTo(NextFireLabel.InHoursMinutes(1, 45))
        }

    @Test
    fun `a time picked earlier than now says it rings tomorrow`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()

            // The AM/PM slip the chip is there to catch: 4:30 is behind
            // us, so it rings tomorrow, 23½ hours away.
            viewModel.onTimePicked(4, 30)
            advanceUntilIdle()

            assertThat(viewModel.countdown()).isEqualTo(NextFireLabel.InHoursMinutes(23, 30))
        }

    @Test
    fun `keeping a new alarm's default time still says when it rings`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 6)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onNewAlarmTimeKept()
            advanceUntilIdle()

            assertThat(viewModel.countdown()).isEqualTo(NextFireLabel.InHoursMinutes(1, 0))
        }

    @Test
    fun `a burst of repeat-day taps is announced once, after it settles`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.alarmSetNotice.test {
                assertThat(awaitItem()).isNull()
                viewModel.onDayToggled(DayOfWeek.MONDAY)
                advanceTimeBy(500)
                viewModel.onDayToggled(DayOfWeek.TUESDAY)
                advanceTimeBy(500)
                viewModel.onDayToggled(DayOfWeek.WEDNESDAY)
                advanceTimeBy(500)
                expectNoEvents()
                advanceUntilIdle()

                // 2026-06-10 is a Wednesday: 7:00 today, two hours out.
                assertThat(awaitItem()?.countdown).isEqualTo(NextFireLabel.InHoursMinutes(2, 0))
                expectNoEvents()
            }
        }

    @Test
    fun `day taps while a notice shows do not restart it before they settle`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()
            viewModel.onTimePicked(9, 0)
            advanceUntilIdle()

            viewModel.alarmSetNotice.test {
                assertThat(awaitItem()?.countdown).isEqualTo(NextFireLabel.InHoursMinutes(4, 0))
                viewModel.onDayToggled(DayOfWeek.MONDAY)
                advanceTimeBy(300)
                viewModel.onDayToggled(DayOfWeek.TUESDAY)
                advanceTimeBy(300)
                expectNoEvents()
                advanceUntilIdle()

                // One more chip, once settled: Wednesday 05:00 to Monday 09:00.
                assertThat(awaitItem()?.countdown).isEqualTo(NextFireLabel.InDaysHours(5, 4))
                expectNoEvents()
            }
        }

    @Test
    fun `leaving while the days settle still announces them, for the list`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val announcer = announcer(harness)
            val viewModel = editor(harness, announcer = announcer)
            advanceUntilIdle()

            viewModel.onDayToggled(DayOfWeek.MONDAY)
            advanceTimeBy(200)
            // What `ViewModel.clear()` does first: the settle must not die with it.
            viewModel.viewModelScope.cancel()
            viewModel.onCleared()
            advanceUntilIdle()

            // Wednesday 05:00 to Monday 07:00.
            assertThat(announcer.notice.first()?.countdown).isEqualTo(NextFireLabel.InDaysHours(5, 2))
        }

    @Test
    fun `arming a skip says it rings at the occurrence after it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onSkipNextChanged(true)
            advanceUntilIdle()

            assertThat(viewModel.countdown()).isEqualTo(NextFireLabel.InDaysHours(1, 2))
        }

    @Test
    fun `a new time switches a switched-off alarm on and says when it rings`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarm(id = 1L, hour = 7, enabled = false)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onTimePicked(6, 45)
            advanceUntilIdle()

            val stored = harness.alarmDao.stored.single()
            assertThat(Triple(stored.enabled, harness.scheduler.next?.fireAt, viewModel.countdown()))
                .isEqualTo(
                    Triple(true, offsetInstant("2026-06-10T06:45+02:00"), NextFireLabel.InHoursMinutes(1, 45)),
                )
        }

    @Test
    fun `a change that moves no fire time says nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onLabelTyped("Gym")
            viewModel.onSnoozeMinutesChanged(5)
            advanceUntilIdle()

            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    @Test
    fun `a notice shown to the end is gone`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()
            viewModel.onTimePicked(6, 45)
            advanceUntilIdle()

            viewModel.onAlarmSetNoticeShown(checkNotNull(viewModel.alarmSetNotice.first()))

            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    @Test
    fun `a notice nobody showed in time is dropped, not shown stale`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()
            viewModel.onTimePicked(6, 45)
            advanceUntilIdle()

            // Monotonic: a wall clock set back an hour must not make it fresh again.
            elapsed.advance(1.hours)
            harness.wallClock.instant = fiveToday - 1.hours

            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    @Test
    fun `a notice about another alarm is not shown in this editor`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(id = 1L, hour = 7)
            harness.givenAlarmWith(id = 2L, hour = 22)
            val announcer = announcer(harness)
            val viewModel = editor(harness, alarmId = 2L, announcer = announcer)
            advanceUntilIdle()

            announcer.announce(1L)
            advanceUntilIdle()

            assertThat(announcer.notice.first()?.alarmId to viewModel.alarmSetNotice.first())
                .isEqualTo(1L to null)
        }

    @Test
    fun `deleting the alarm takes its notice back`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val announcer = announcer(harness)
            val viewModel = editor(harness, announcer = announcer)
            advanceUntilIdle()
            viewModel.onTimePicked(6, 45)
            advanceUntilIdle()

            viewModel.onDelete()
            advanceUntilIdle()

            assertThat(announcer.notice.first()).isNull()
        }

    @Test
    fun `a ring moved by another path is announced with its new countdown`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            val viewModel = editor(harness)
            advanceUntilIdle()
            viewModel.onTimePicked(7, 0)
            advanceUntilIdle()

            // A skip armed from the upcoming-alarm notification: no retract.
            harness.alarms.setSkipNextOccurrence(1L, true)

            assertThat(viewModel.countdown()).isEqualTo(NextFireLabel.InDaysHours(1, 2))
        }

    @Test
    fun `skip then untapping the only day lands in tap order`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7, repeatDays = RepeatDays.of(DayOfWeek.MONDAY))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onSkipNextChanged(true)
            viewModel.onDayToggled(DayOfWeek.MONDAY)
            advanceUntilIdle()

            val stored = harness.alarmDao.stored.single()
            assertThat(stored.enabled to stored.skipNextOccurrence).isEqualTo(true to false)
        }

    @Test
    fun `confirming a switched-off alarm's unchanged time leaves it off`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarm(id = 1L, hour = 7, enabled = false)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onTimePicked(7, 0)
            advanceUntilIdle()

            assertThat(harness.alarmDao.stored.single().enabled).isFalse()
            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    @Test
    fun `an alarm switched off by another path is not announced as set`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()
            viewModel.onTimePicked(6, 45)
            advanceUntilIdle()

            // The ring screen, a notification or an intent: none of them retracts.
            harness.alarms.setEnabled(1L, enabled = false)

            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    // --- label ---

    @Test
    fun `a typed label is visible at once and stored`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(label = "Gym")
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onLabelTyped("Gy")
            val shown = viewModel.editing().label
            advanceUntilIdle()

            assertThat(shown to harness.alarmDao.stored.single().label).isEqualTo("Gy" to "Gy")
        }

    @Test
    fun `rapid typing stores the last keystroke, in order`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(label = "")
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onLabelTyped("G")
            viewModel.onLabelTyped("Gy")
            viewModel.onLabelTyped("Gym")
            advanceUntilIdle()

            assertThat(harness.alarmDao.stored.single().label).isEqualTo("Gym")
        }

    @Test
    fun `leaving the editor does not lose the last keystroke`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(label = "")
            val viewModel = editor(harness)

            viewModel.onLabelTyped("Gym")
            viewModel.onCleared()
            advanceUntilIdle()

            assertThat(harness.alarmDao.stored.single().label).isEqualTo("Gym")
        }

    @Test
    fun `a keystroke waits on no provider round-trip`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(label = "Gym", ringtoneUri = "content://media/1")
            val viewModel = editor(harness)
            advanceUntilIdle()
            check(viewModel.editing().ringtone.title == "Argon")
            val queriesAfterLoad = catalog.metadataCalls

            // The provider now blocks. The label field feeds the state straight
            // back into the text field, so a render that awaits the catalog per
            // keystroke makes the field lag the IME.
            catalog.titleGate = CompletableDeferred()
            viewModel.onLabelTyped("Gy")
            advanceUntilIdle()

            assertThat(viewModel.editing().label to catalog.metadataCalls)
                .isEqualTo("Gy" to queriesAfterLoad)
        }

    @Test
    fun `a label change moves no registration`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(hour = 7)
        harness.engine.reschedule()
        val viewModel = editor(harness)
        advanceUntilIdle()
        val registrations = harness.scheduler.scheduleNextCalls

        viewModel.onLabelTyped("Gym")
        advanceUntilIdle()

        assertThat(harness.scheduler.scheduleNextCalls to harness.scheduler.next?.fireAt)
            .isEqualTo(registrations to sevenToday)
    }

    // --- overrides ---

    @Test
    fun `a stored false override is a choice, not an absence`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onVibrateChanged(false)
            advanceUntilIdle()

            assertThat(harness.alarmDao.stored.single().vibrate to viewModel.editing().vibrate)
                .isEqualTo(false to OverrideValue(false, inherited = false))
        }

    @Test
    fun `choosing app default clears the override`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(vibrate = false)
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onVibrateChanged(null)
        advanceUntilIdle()

        assertThat(harness.alarmDao.stored.single().vibrate to viewModel.editing().vibrate)
            .isEqualTo(null to OverrideValue(true, inherited = true))
    }

    @Test
    fun `choosing silent stores the sentinel`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith()
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onRingtoneChosen(Ringtones.SILENT_URI)
        advanceUntilIdle()

        assertThat(harness.alarmDao.stored.single().ringtoneUri to viewModel.editing().ringtone.silent)
            .isEqualTo(Ringtones.SILENT_URI to true)
    }

    @Test
    fun `a ringtone change moves no registration`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(hour = 7)
        harness.engine.reschedule()
        val viewModel = editor(harness)
        advanceUntilIdle()
        val registrations = harness.scheduler.scheduleNextCalls

        viewModel.onRingtoneChosen("content://media/2")
        advanceUntilIdle()

        assertThat(harness.scheduler.scheduleNextCalls to harness.scheduler.next?.fireAt)
            .isEqualTo(registrations to sevenToday)
    }

    @Test
    fun `an unreadable sound is reported, never rewritten`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            catalog.unplayable = setOf("content://media/9")
            harness.givenAlarmWith(ringtoneUri = "content://media/9")

            val viewModel = editor(harness)
            advanceUntilIdle()

            val ringtone = viewModel.editing().ringtone
            assertThat(listOf(ringtone.unavailable, ringtone.storedUri, harness.alarmDao.stored.single().ringtoneUri))
                .containsExactly(true, "content://media/9", "content://media/9")
                .inOrder()
        }

    // --- the SAF pick ---

    @Test
    fun `a picked document's grant is taken and its uri stored`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            catalog.canPersist = true
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onDocumentPicked("content://docs/a")
            advanceUntilIdle()

            assertThat(
                listOf(
                    catalog.persisted,
                    harness.alarmDao.stored.single().ringtoneUri,
                    viewModel.editing().ringtone.accessMayLapse,
                ),
            ).containsExactly(listOf("content://docs/a"), "content://docs/a", false).inOrder()
        }

    @Test
    fun `a grant that cannot be made persistent is disclosed, not refused`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            catalog.canPersist = false
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onDocumentPicked("content://docs/a")
            advanceUntilIdle()

            assertThat(
                harness.alarmDao.stored.single().ringtoneUri to viewModel.editing().ringtone.accessMayLapse,
            ).isEqualTo("content://docs/a" to true)
        }

    @Test
    fun `a cancelled pick changes nothing`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith()
        val viewModel = editor(harness)
        advanceUntilIdle()
        val before = viewModel.state.value

        viewModel.onDocumentPicked(null)
        advanceUntilIdle()

        assertThat(harness.alarmDao.stored.single().ringtoneUri to viewModel.state.value)
            .isEqualTo(null to before)
    }

    // --- the picker and the preview ---

    @Test
    fun `opening the picker loads the device's tones once`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()
            check(viewModel.ringtonePicker.value == null)

            viewModel.onOpenRingtonePicker()
            val whileLoading = viewModel.ringtonePicker.value
            advanceUntilIdle()

            val settled = viewModel.ringtonePicker.value
            assertThat(
                listOf(
                    whileLoading?.loading,
                    settled?.loading,
                    settled?.options?.filterIsInstance<RingtoneChoice.Sound>()?.map { it.uri },
                    catalog.alarmTonesCalls,
                ),
            ).containsExactly(
                true,
                false,
                catalog.tones.map { it.uri },
                1,
            ).inOrder()
        }

    @Test
    fun `a device with no sounds still offers the stored one`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            catalog.tones = emptyList()
            catalog.titles = mapOf("content://docs/a" to "Mine")
            harness.givenAlarmWith(ringtoneUri = "content://docs/a")
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onOpenRingtonePicker()
            advanceUntilIdle()

            val picker = viewModel.ringtonePicker.value
            assertThat(
                picker?.options?.filterIsInstance<RingtoneChoice.Sound>()?.map { it.uri } to
                    picker?.deviceHasNoSounds,
            ).isEqualTo(listOf("content://docs/a") to true)
        }

    @Test
    fun `a device whose only sound is the bundled one still says it has none`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            catalog.tones = listOf(RingtoneOption(Ringtones.TIMER_EXPIRED_URI, "Timer expired"))
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onOpenRingtonePicker()
            advanceUntilIdle()

            val picker = viewModel.ringtonePicker.value
            assertThat(
                picker?.options?.filterIsInstance<RingtoneChoice.Sound>()?.map { it.uri } to
                    picker?.deviceHasNoSounds,
            ).isEqualTo(listOf(Ringtones.TIMER_EXPIRED_URI) to true)
        }

    @Test
    fun `choosing an option stops the preview and closes the picker`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith()
            val viewModel = editor(harness)
            advanceUntilIdle()
            viewModel.onOpenRingtonePicker()
            viewModel.onPreview("content://media/1")
            advanceUntilIdle()

            viewModel.onRingtoneChosen("content://media/1")
            advanceUntilIdle()

            assertThat(previewer.events.last() to viewModel.ringtonePicker.value)
                .isEqualTo(PreviewEvent.Stopped to null)
        }

    @Test
    fun `a second preview stops the first`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith()
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onPreview("content://media/1")
        advanceUntilIdle()
        viewModel.onPreview("content://media/2")
        advanceUntilIdle()

        assertThat(previewer.events).containsExactly(
            PreviewEvent.Played("content://media/1"),
            PreviewEvent.Stopped,
            PreviewEvent.Played("content://media/2"),
        ).inOrder()
    }

    @Test
    fun `previewing nothing or silence only stops`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith()
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onPreview(null)
        viewModel.onPreview(Ringtones.SILENT_URI)
        advanceUntilIdle()

        assertThat(previewer.events.filterIsInstance<PreviewEvent.Played>() to previewer.events.isNotEmpty())
            .isEqualTo(emptyList<PreviewEvent.Played>() to true)
    }

    @Test
    fun `leaving the editor stops the preview`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith()
        val viewModel = editor(harness)
        advanceUntilIdle()
        viewModel.onPreview("content://media/1")
        advanceUntilIdle()

        viewModel.onCleared()
        advanceUntilIdle()

        assertThat(previewer.events.last()).isEqualTo(PreviewEvent.Stopped)
    }

    // --- skip ---

    @Test
    fun `arming a skip moves the registration to the occurrence after it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onSkipNextChanged(true)
            advanceUntilIdle()

            assertThat(
                listOf(
                    harness.alarmDao.stored.single().skipNextOccurrence,
                    harness.scheduler.next?.fireAt,
                    viewModel.editing().skipNextOccurrence,
                ),
            ).containsExactly(true, sevenTomorrow, true).inOrder()
        }

    @Test
    fun `a one-shot alarm cannot skip its only occurrence`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7, repeatDays = RepeatDays.NONE)

            val viewModel = editor(harness)
            advanceUntilIdle()

            assertThat(viewModel.editing().canSkipNext).isFalse()
        }

    // --- delete ---

    @Test
    fun `deleting the alarm leaves the editor gone`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(hour = 7)
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onDelete()
        advanceUntilIdle()

        assertThat(harness.alarmDao.stored to viewModel.state.value)
            .isEqualTo(emptyList<Any>() to AlarmEditorUiState.Gone)
    }

    @Test
    fun `the ringing alarm is not deleted round its ring screen`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onDelete()
            advanceUntilIdle()

            assertThat(listOf(harness.ring.ringing.value, harness.alarmDao.stored.map { it.id }))
                .isEqualTo(listOf(1L, listOf(1L)))
            assertThat(viewModel.state.value).isInstanceOf(AlarmEditorUiState.Editing::class.java)
            viewModel.openRingScreen.test { assertThat(awaitItem()).isEqualTo(Unit) }
        }

    @Test
    fun `deleting hands the alarm to the list's undo, and the undo puts it back`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            harness.engine.reschedule()
            val undo = AlarmUndo(FakeElapsedRealtimeClock())
            val viewModel = editor(harness, undo = undo)
            advanceUntilIdle()
            val before = harness.alarmDao.stored

            viewModel.onDelete()
            advanceUntilIdle()
            val deleted = checkNotNull(undo.pending.value)
            // The editor's ViewModel is gone by now; the list's restores.
            harness.engine.restore(deleted)

            assertThat(harness.alarmDao.stored to harness.scheduler.next?.alarmId)
                .isEqualTo(before to 1L)
        }

    @Test
    fun `deleting the last alarm clears the slot`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(hour = 7)
        harness.engine.reschedule()
        val viewModel = editor(harness)
        advanceUntilIdle()
        check(harness.scheduler.next != null)

        viewModel.onDelete()
        advanceUntilIdle()

        assertThat(harness.scheduler.next).isNull()
    }

    // --- concurrency ---

    @Test
    fun `two changes in a row both survive`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir, now = fiveToday)
        harness.givenAlarmWith(hour = 7)
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onSnoozeLimitChanged(1)
        viewModel.onTimePicked(6, 45)
        advanceUntilIdle()

        val stored = harness.alarmDao.stored.single()
        assertThat(stored.snoozeLimit to TimeOfDay(stored.hour, stored.minute))
            .isEqualTo(1 to TimeOfDay(6, 45))
    }

    @Test
    fun `an engine disable underneath the editor is not clobbered`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = fiveToday)
            harness.givenAlarmWith(hour = 7)
            val viewModel = editor(harness)
            advanceUntilIdle()

            harness.alarms.setEnabled(1L, enabled = false)
            viewModel.onVolumeRampChanged(30)
            advanceUntilIdle()

            val stored = harness.alarmDao.stored.single()
            assertThat(stored.volumeRampSeconds to stored.enabled).isEqualTo(30 to false)
        }
}
