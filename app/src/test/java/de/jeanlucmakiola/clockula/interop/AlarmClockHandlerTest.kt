package de.jeanlucmakiola.clockula.interop

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.interop.AlarmClockContract
import de.jeanlucmakiola.clockula.domain.interop.AlarmClockRequest
import de.jeanlucmakiola.clockula.domain.interop.AlarmClockRequests
import de.jeanlucmakiola.clockula.domain.interop.AlarmSearch
import de.jeanlucmakiola.clockula.domain.interop.AlarmSpec
import de.jeanlucmakiola.clockula.domain.interop.IntentExtras
import de.jeanlucmakiola.clockula.domain.interop.InteropOutcome
import de.jeanlucmakiola.clockula.domain.interop.InteropSurface
import de.jeanlucmakiola.clockula.domain.interop.TimerSearch
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.InteropHarness
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.interopHarness
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The orchestrator, over both real engines and one DataStore. Every write in
 * this milestone goes through a repository or an engine, so this is where the
 * contract's promises are proved: an identical alarm is re-used rather than
 * duplicated, a `SKIP_UI` alarm is transient, an incomplete spec still lands
 * the user in an editor on a real row, and a search that matches two alarms
 * asks rather than guessing (M9 D6–D12).
 */
class AlarmClockHandlerTest {

    private val fiveAm = instantAt(BERLIN, "2026-06-10T05:00")
    private val sevenThirtyToday = offsetInstant("2026-06-10T07:30+02:00")

    private fun spec(
        time: TimeOfDay? = TimeOfDay(7, 30),
        repeatDays: RepeatDays = RepeatDays.NONE,
        label: String = "Gym",
        ringtoneUri: String? = "content://media/42",
        vibrate: Boolean? = true,
    ) = AlarmSpec(time, repeatDays, label, ringtoneUri, vibrate)

    private fun setAlarm(spec: AlarmSpec = spec(), skipUi: Boolean = false) =
        AlarmClockRequest.SetAlarm(spec, skipUi)

    // --- SET_ALARM ---

    @Test
    fun `a complete spec writes exactly one enabled alarm and shows nothing`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)

            val outcome = harness.handler.handle(setAlarm(skipUi = true))

            val alarm = harness.storedAlarms().single()
            assertThat(
                listOf(
                    alarm.time,
                    alarm.enabled,
                    alarm.label,
                    alarm.repeatDays,
                    alarm.ringtoneUri,
                    alarm.vibrate,
                    outcome,
                ),
            ).containsExactly(
                TimeOfDay(7, 30),
                true,
                "Gym",
                RepeatDays.NONE,
                "content://media/42",
                true,
                InteropOutcome.Done,
            ).inOrder()
        }

    @Test
    fun `an alarm set behind the user's back is transient`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)

        harness.handler.handle(setAlarm(skipUi = true))

        assertThat(harness.storedAlarms().single().deleteAfterUse).isTrue()
    }

    @Test
    fun `a repeating alarm is never transient, however it was set`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)

        harness.handler.handle(setAlarm(spec(repeatDays = RepeatDays.WEEKDAYS), skipUi = true))

        assertThat(harness.storedAlarms().single().deleteAfterUse).isFalse()
    }

    @Test
    fun `an alarm the user was shown is theirs to keep`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)

        val outcome = harness.handler.handle(setAlarm(skipUi = false))

        assertThat(listOf(harness.storedAlarms().single().deleteAfterUse, outcome))
            .containsExactly(false, InteropOutcome.Show(InteropSurface.ALARMS)).inOrder()
    }

    @Test
    fun `setting an alarm registers it with the system`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)

        harness.handler.handle(setAlarm())

        assertThat(harness.alarmScheduler.next?.fireAt).isEqualTo(sevenThirtyToday)
    }

    @Test
    fun `an identical alarm is re-used rather than duplicated`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(harness.alarmFor(id = 2L))

        harness.handler.handle(setAlarm())

        val alarm = harness.storedAlarms().single()
        assertThat(listOf(alarm.id, alarm.enabled)).containsExactly(2L, true).inOrder()
    }

    @Test
    fun `re-using an alarm clears a pending skip, which would eat the occurrence just asked for`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(harness.alarmFor(id = 2L, skipNextOccurrence = true))

        harness.handler.handle(setAlarm())

        assertThat(harness.storedAlarms().single().skipNextOccurrence).isFalse()
    }

    @Test
    fun `an alarm with a scheduled date is not re-used, so neither the date nor the caller's alarm is lost`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(harness.alarmFor(id = 2L).copy(scheduledDate = LocalDate.of(2026, 6, 20)))

        harness.handler.handle(setAlarm())

        val stored = harness.storedAlarms()
        assertThat(stored).hasSize(2)
        assertThat(stored.single { it.id == 2L }.scheduledDate).isEqualTo(LocalDate.of(2026, 6, 20))
        assertThat(harness.alarmScheduler.next?.fireAt).isEqualTo(sevenThirtyToday)
    }

    @Test
    fun `a paused alarm is not re-used, so the pause survives and the caller's alarm still rings`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        val pause = PauseRange(LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 20))
        harness.givenAlarm(harness.alarmFor(id = 2L, repeatDays = RepeatDays.EVERY_DAY).copy(pause = pause))

        harness.handler.handle(setAlarm(spec(repeatDays = RepeatDays.EVERY_DAY)))

        val stored = harness.storedAlarms()
        assertThat(stored).hasSize(2)
        assertThat(stored.single { it.id == 2L }.pause).isEqualTo(pause)
        assertThat(harness.alarmScheduler.next?.fireAt).isEqualTo(sevenThirtyToday)
    }

    @Test
    fun `a date that has gone by no longer stops an alarm being re-used`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(harness.alarmFor(id = 2L).copy(enabled = false, scheduledDate = LocalDate.of(2026, 6, 9)))

        harness.handler.handle(setAlarm())

        val alarm = harness.storedAlarms().single()
        assertThat(listOf(alarm.id, alarm.enabled)).containsExactly(2L, true).inOrder()
    }

    @Test
    fun `a re-used alarm never becomes transient`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(harness.alarmFor(id = 2L))

        harness.handler.handle(setAlarm(skipUi = true))

        assertThat(harness.storedAlarms().single().deleteAfterUse).isFalse()
    }

    @Test
    fun `an alarm differing only in its label is a different alarm`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(harness.alarmFor(id = 2L, label = "Yoga"))

        harness.handler.handle(setAlarm())

        assertThat(harness.storedAlarms()).hasSize(2)
    }

    @Test
    fun `two identical alarms hand the tie to the lower id`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(harness.alarmFor(id = 2L))
        harness.givenAlarm(harness.alarmFor(id = 5L))

        harness.handler.handle(setAlarm())

        assertThat(harness.storedAlarms().filter { it.enabled }.map { it.id }).containsExactly(2L)
    }

    @Test
    fun `an incomplete spec creates the alarm it can and opens its editor`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T05:12"))

            val outcome = harness.handler.handle(
                setAlarm(spec(time = null, repeatDays = RepeatDays.of(DayOfWeek.MONDAY))),
            )

            val alarm = harness.storedAlarms().single()
            assertThat(
                listOf(
                    alarm.time,
                    alarm.label,
                    alarm.repeatDays,
                    alarm.ringtoneUri,
                    alarm.vibrate,
                    alarm.enabled,
                    outcome,
                ),
            ).containsExactly(
                TimeOfDay(6, 0),
                "Gym",
                RepeatDays.of(DayOfWeek.MONDAY),
                "content://media/42",
                true,
                true,
                InteropOutcome.OpenAlarmEditor(alarm.id),
            ).inOrder()
        }

    @Test
    fun `an alarm the user is about to take ownership of is never transient`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)

            harness.handler.handle(setAlarm(spec(time = null)))

            assertThat(harness.storedAlarms().single().deleteAfterUse).isFalse()
        }

    @Test
    fun `an intent hostile in every extra still leaves exactly one alarm and an editor`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        val request = AlarmClockRequests.parse(
            AlarmClockContract.ACTION_SET_ALARM,
            dataUri = null,
            extras = IntentExtras(
                mapOf(
                    AlarmClockContract.EXTRA_HOUR to "x",
                    AlarmClockContract.EXTRA_MINUTES to 99,
                    AlarmClockContract.EXTRA_DAYS to "mon",
                    AlarmClockContract.EXTRA_RINGTONE to "javascript:0",
                    AlarmClockContract.EXTRA_VIBRATE to "yes",
                    AlarmClockContract.EXTRA_MESSAGE to "\u0001".repeat(5_000),
                    AlarmClockContract.EXTRA_SKIP_UI to 1,
                ),
            ),
        )

        val outcome = harness.handler.handle(request)

        assertThat(harness.storedAlarms()).hasSize(1)
        assertThat(outcome).isInstanceOf(InteropOutcome.OpenAlarmEditor::class.java)
    }

    // --- SET_TIMER ---

    @Test
    fun `a timer set behind the user's back is running and transient`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)

            val outcome = harness.handler.handle(
                AlarmClockRequest.SetTimer(5.minutes, "Pasta", skipUi = true),
            )

            val timer = harness.storedTimers().single()
            assertThat(listOf(timer.state, timer.label, timer.deleteAfterUse, outcome))
                .containsExactly(TimerState.RUNNING, "Pasta", true, InteropOutcome.Done).inOrder()
        }

    @Test
    fun `the contract always starts the timer, window or no window`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)

            val outcome = harness.handler.handle(
                AlarmClockRequest.SetTimer(5.minutes, "Pasta", skipUi = false),
            )

            val timer = harness.storedTimers().single()
            assertThat(listOf(timer.state, timer.deleteAfterUse, outcome))
                .containsExactly(
                    TimerState.RUNNING,
                    false,
                    InteropOutcome.Show(InteropSurface.TIMERS),
                ).inOrder()
        }

    @Test
    fun `an identical unused timer is re-used and started`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenTimer(idleTimer(id = 3L, duration = 5.minutes, label = "Pasta"))

        harness.handler.handle(AlarmClockRequest.SetTimer(5.minutes, "Pasta", skipUi = true))

        val timer = harness.storedTimers().single()
        assertThat(listOf(timer.id, timer.state, timer.deleteAfterUse))
            .containsExactly(3L, TimerState.RUNNING, false).inOrder()
    }

    @Test
    fun `a running countdown is never restarted under somebody's feet`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)
            harness.givenTimer(
                runningTimerWith(
                    id = 3L,
                    left = 2.minutes,
                    elapsedNow = 1_000.seconds,
                    wallNow = T0,
                    duration = 5.minutes,
                    label = "Pasta",
                ),
            )

            harness.handler.handle(AlarmClockRequest.SetTimer(5.minutes, "Pasta", skipUi = true))

            assertThat(harness.storedTimers()).hasSize(2)
        }

    @Test
    fun `a timer with no length writes nothing and opens the keypad`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)

            val outcome = harness.handler.handle(
                AlarmClockRequest.SetTimer(length = null, label = "Pasta", skipUi = false),
            )

            assertThat(harness.storedTimers()).isEmpty()
            assertThat(outcome).isEqualTo(InteropOutcome.ComposeTimer)
        }

    // --- SHOW_* ---

    @Test
    fun `showing the alarms writes nothing`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)

        val outcome = harness.handler.handle(AlarmClockRequest.Show(InteropSurface.ALARMS))

        assertThat(outcome).isEqualTo(InteropOutcome.Show(InteropSurface.ALARMS))
        assertThat(harness.storedAlarms() + harness.storedTimers()).isEmpty()
    }

    @Test
    fun `showing the timers writes nothing`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)

        val outcome = harness.handler.handle(AlarmClockRequest.Show(InteropSurface.TIMERS))

        assertThat(outcome).isEqualTo(InteropOutcome.Show(InteropSurface.TIMERS))
        assertThat(harness.storedAlarms() + harness.storedTimers()).isEmpty()
    }

    // --- DISMISS_ALARM ---

    @Test
    fun `the only enabled alarm is dismissed without asking`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7))

        val outcome = harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.Unspecified))

        assertThat(listOf(harness.alarms.find(1L)!!.enabled, outcome))
            .containsExactly(false, InteropOutcome.Done).inOrder()
    }

    @Test
    fun `three enabled alarms make the app ask, and write nothing`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        listOf(1L to 6, 2L to 7, 3L to 8).forEach { (id, hour) ->
            harness.givenAlarm(alarmAt(id = id, hour = hour))
        }
        val before = harness.alarmDao.stored

        val outcome = harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.Unspecified))

        assertThat(outcome)
            .isEqualTo(InteropOutcome.ChooseAlarmToDismiss(listOf(1L, 2L, 3L)))
        assertThat(harness.alarmDao.stored).isEqualTo(before)
    }

    @Test
    fun `nothing to dismiss opens the alarms tab and writes nothing`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)
            harness.givenAlarm(alarmAt(id = 1L, hour = 7, enabled = false))
            val before = harness.alarmDao.stored

            val outcome = harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.Unspecified))

            assertThat(outcome).isEqualTo(InteropOutcome.Show(InteropSurface.ALARMS))
            assertThat(harness.alarmDao.stored).isEqualTo(before)
        }

    @Test
    fun `the next search dismisses the alarm that is actually ringing`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)
            harness.givenAlarm(alarmAt(id = 1L, hour = 7))
            harness.givenAlarm(alarmAt(id = 2L, hour = 8))
            harness.alarmEngine.reschedule()
            harness.givenRinging(alarmId = 1L, at = offsetInstant("2026-06-10T07:00+02:00"))

            harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.Next))

            assertThat(listOf(harness.alarms.find(1L)!!.enabled, harness.alarms.find(2L)!!.enabled))
                .containsExactly(false, true).inOrder()
        }

    @Test
    fun `the all search dismisses every alarm and never asks`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        listOf(1L to 6, 2L to 7, 3L to 8).forEach { (id, hour) ->
            harness.givenAlarm(alarmAt(id = id, hour = hour))
        }

        val outcome = harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.All))

        assertThat(harness.storedAlarms().map { it.enabled }).containsExactly(false, false, false)
        assertThat(outcome).isEqualTo(InteropOutcome.Done)
    }

    @Test
    fun `two alarms at the named time make the app ask`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7, minute = 30))
        harness.givenAlarm(alarmAt(id = 2L, hour = 7, minute = 30))
        val before = harness.alarmDao.stored

        val outcome = harness.handler.handle(
            AlarmClockRequest.DismissAlarm(AlarmSearch.AtTime(450, null)),
        )

        assertThat(outcome).isEqualTo(InteropOutcome.ChooseAlarmToDismiss(listOf(1L, 2L)))
        assertThat(harness.alarmDao.stored).isEqualTo(before)
    }

    @Test
    fun `one alarm at the named time is dismissed`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7, minute = 30))

        harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.AtTime(450, null)))

        assertThat(harness.alarms.find(1L)!!.enabled).isFalse()
    }

    @Test
    fun `an alarm named by its label is dismissed`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7, label = "Morning gym"))

        harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.ByLabel("gym")))

        assertThat(harness.alarms.find(1L)!!.enabled).isFalse()
    }

    @Test
    fun `an alarm named by a deeplink is dismissed`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 4L, hour = 7))

        harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.ById(4L)))

        assertThat(harness.alarms.find(4L)!!.enabled).isFalse()
    }

    /**
     * A URI that is present and unreadable used to fall through to the search
     * mode — with none given, to the unspecified search's *every enabled
     * alarm*. A caller that named one alarm and mistyped its id then disabled
     * the user's only alarm, silently, with no dialog and no window.
     */
    @Test
    fun `a mistyped alarm deeplink dismisses nothing`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7))
        val before = harness.alarmDao.stored

        val outcome = harness.handler.handle(
            AlarmClockRequests.parse(
                AlarmClockContract.ACTION_DISMISS_ALARM,
                dataUri = "betterclock://alarm/x",
                extras = IntentExtras.EMPTY,
            ),
        )

        assertThat(harness.alarmDao.stored).isEqualTo(before)
        assertThat(outcome).isEqualTo(InteropOutcome.Show(InteropSurface.ALARMS))
    }

    @Test
    fun `an unusable search writes nothing and opens the alarms tab`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)
            harness.givenAlarm(alarmAt(id = 1L, hour = 7))
            val before = harness.alarmDao.stored

            val outcome = harness.handler.handle(AlarmClockRequest.DismissAlarm(AlarmSearch.Unusable))

            assertThat(outcome).isEqualTo(InteropOutcome.Show(InteropSurface.ALARMS))
            assertThat(harness.alarmDao.stored).isEqualTo(before)
        }

    // --- SNOOZE_ALARM ---

    @Test
    fun `snoozing the ringing alarm honours the minutes the intent asked for`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7))
        harness.alarmEngine.reschedule()
        val ringingAt = offsetInstant("2026-06-10T07:00+02:00")
        harness.givenRinging(alarmId = 1L, at = ringingAt)

        val outcome = harness.handler.handle(AlarmClockRequest.SnoozeAlarm(5))

        assertThat(listOf(harness.states.state(1L).snoozedUntil, outcome))
            .containsExactly(ringingAt + 5.minutes, InteropOutcome.Done).inOrder()
    }

    @Test
    fun `snoozing with nothing ringing writes nothing`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7))
        harness.alarmEngine.reschedule()
        val before = harness.alarmDao.stored to harness.stateDao.stored

        val outcome = harness.handler.handle(AlarmClockRequest.SnoozeAlarm(5))

        assertThat(harness.alarmDao.stored to harness.stateDao.stored).isEqualTo(before)
        assertThat(outcome).isEqualTo(InteropOutcome.Done)
    }

    @Test
    fun `an intent asking for a thousand-minute snooze gets an hour, end to end`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenAlarm(alarmAt(id = 1L, hour = 7))
        harness.alarmEngine.reschedule()
        val ringingAt = offsetInstant("2026-06-10T07:00+02:00")
        harness.givenRinging(alarmId = 1L, at = ringingAt)
        val request = AlarmClockRequests.parse(
            AlarmClockContract.ACTION_SNOOZE_ALARM,
            dataUri = null,
            extras = IntentExtras(mapOf(AlarmClockContract.EXTRA_ALARM_SNOOZE_DURATION to 999)),
        )

        harness.handler.handle(request)

        assertThat(harness.states.state(1L).snoozedUntil).isEqualTo(ringingAt + 60.minutes)
    }

    // --- DISMISS_TIMER ---

    @Test
    fun `dismissing every expired timer resets them all`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenTimer(expiredTimer(id = 1L, sortOrder = 0))
        harness.givenTimer(expiredTimer(id = 2L, sortOrder = 1))

        val outcome = harness.handler.handle(AlarmClockRequest.DismissTimer(TimerSearch.AllExpired))

        assertThat(harness.storedTimers().map { it.state })
            .containsExactly(TimerState.IDLE, TimerState.IDLE)
        assertThat(outcome).isEqualTo(InteropOutcome.Done)
    }

    @Test
    fun `a deeplinked timer is the only one dismissed`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        harness.givenTimer(expiredTimer(id = 1L, sortOrder = 0))
        harness.givenTimer(expiredTimer(id = 2L, sortOrder = 1))

        harness.handler.handle(AlarmClockRequest.DismissTimer(TimerSearch.ById(1L)))

        assertThat(harness.storedTimers().map { it.state })
            .containsExactly(TimerState.IDLE, TimerState.EXPIRED).inOrder()
    }

    /**
     * The same widening on the timer side, and worse: a transient timer is
     * **deleted** by its dismissal, so one mistyped id used to destroy every
     * expired timer the user had left standing.
     */
    @Test
    fun `a mistyped timer deeplink leaves every expired timer standing`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)
            harness.givenTimer(expiredTimer(id = 1L, sortOrder = 0))
            harness.givenTimer(expiredTimer(id = 2L, sortOrder = 1))

            val outcome = harness.handler.handle(
                AlarmClockRequests.parse(
                    AlarmClockContract.ACTION_DISMISS_TIMER,
                    dataUri = "betterclock://timer/abc",
                    extras = IntentExtras.EMPTY,
                ),
            )

            assertThat(harness.storedTimers().map { it.state })
                .containsExactly(TimerState.EXPIRED, TimerState.EXPIRED)
            assertThat(outcome).isEqualTo(InteropOutcome.Show(InteropSurface.TIMERS))
        }

    @Test
    fun `a running timer named by a deeplink is left running`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)
        val running = harness.givenTimer(
            runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = 1_000.seconds, wallNow = T0),
        )

        harness.handler.handle(AlarmClockRequest.DismissTimer(TimerSearch.ById(1L)))

        assertThat(harness.storedTimers().single()).isEqualTo(running)
    }

    // --- totality ---

    @Test
    fun `an unsupported request writes nothing and shows nothing`(@TempDir tempDir: Path) = runTest {
        val harness = interopHarness(tempDir, now = fiveAm)

        val outcome = harness.handler.handle(AlarmClockRequest.Unsupported)

        assertThat(harness.storedAlarms() + harness.storedTimers()).isEmpty()
        assertThat(outcome).isEqualTo(InteropOutcome.Done)
    }

    @Test
    fun `every bare action handles against an empty database without running away`(
        @TempDir tempDir: Path,
    ) = runTest {
        for (action in AlarmClockContract.ACTIONS) {
            val harness = InteropHarness(
                tempDir = tempDir.resolve(action.substringAfterLast('.')).also { it.toFile().mkdirs() },
                storeScope = backgroundScope,
                now = fiveAm,
            )

            harness.handler.handle(AlarmClockRequests.parse(action, null, IntentExtras.EMPTY))

            assertThat(harness.storedAlarms().size).isAtMost(1)
            assertThat(harness.storedTimers().size).isAtMost(1)
        }
    }

    @Test
    fun `a silent ringtone survives the whole path onto the stored alarm`(@TempDir tempDir: Path) =
        runTest {
            val harness = interopHarness(tempDir, now = fiveAm)

            harness.handler.handle(setAlarm(spec(ringtoneUri = Ringtones.SILENT_URI), skipUi = true))

            assertThat(harness.storedAlarms().single().ringtoneUri).isEqualTo(Ringtones.SILENT_URI)
        }
}
