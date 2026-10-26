package de.jeanlucmakiola.clockula.alarm

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.alarm.DismissOutcome
import de.jeanlucmakiola.clockula.domain.alarm.SnoozeOutcome
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.RingEvent
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The two engine verbs the `AlarmClock` contract needs, and the transient-alarm
 * branch that keeps a voice user's list from becoming a graveyard of dead
 * 06:30 rows. Both live under the engine's lock because all of it moves the
 * ring slot, the auto-silence backstop and the next-alarm registration — state
 * a handler calling three repositories in a row would race (M9 D10, D14, D15).
 */
class AlarmEngineInteropTest {

    private val sevenToday = offsetInstant("2026-06-10T07:00+02:00")
    private val sevenTomorrow = offsetInstant("2026-06-11T07:00+02:00")

    @Test
    fun `dismissing a ringing alarm stops the ring and closes the cycle`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.engine.reschedule()
            harness.givenRinging(alarmId = 1L, at = sevenToday)

            val outcome = harness.engine.dismissUpcoming(1L)

            assertThat(
                listOf(
                    harness.ring.events.last(),
                    harness.scheduler.autoSilence,
                    harness.states.state(1L).ringingSince,
                    outcome,
                ),
            ).containsExactly(
                RingEvent.Stopped(1L),
                null,
                null,
                DismissOutcome.Dismissed(1L),
            ).inOrder()
        }

    @Test
    fun `dismissing a repeating alarm skips only its upcoming instance`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()

            val outcome = harness.engine.dismissUpcoming(1L)

            val alarm = harness.alarms.find(1L)!!
            assertThat(
                listOf(
                    alarm.skipNextOccurrence,
                    alarm.enabled,
                    harness.scheduler.next?.fireAt,
                    outcome,
                ),
            ).containsExactly(true, true, sevenTomorrow, DismissOutcome.SkippedNext(1L)).inOrder()
        }

    @Test
    fun `dismissing a one-shot alarm disables it and clears the slot`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.engine.reschedule()

            val outcome = harness.engine.dismissUpcoming(1L)

            assertThat(
                listOf(harness.alarms.find(1L)!!.enabled, harness.scheduler.next, outcome),
            ).containsExactly(false, null, DismissOutcome.Disabled(1L)).inOrder()
        }

    @Test
    fun `a disabled alarm has nothing to dismiss`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7, enabled = false)
        harness.engine.reschedule()
        val before = harness.alarmDao.stored

        val outcome = harness.engine.dismissUpcoming(1L)

        assertThat(listOf(outcome, harness.alarmDao.stored))
            .containsExactly(DismissOutcome.NotFound, before).inOrder()
    }

    @Test
    fun `an id no alarm has writes nothing and throws nothing`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7)
        harness.engine.reschedule()
        val before = harness.alarmDao.stored

        val outcome = harness.engine.dismissUpcoming(404L)

        assertThat(listOf(outcome, harness.alarmDao.stored))
            .containsExactly(DismissOutcome.NotFound, before).inOrder()
    }

    @Test
    fun `dismissing a snoozed alarm drops the snooze`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sevenToday)
        harness.engine.snooze(1L)

        val outcome = harness.engine.dismissUpcoming(1L)

        assertThat(listOf(harness.states.state(1L).snoozedUntil, outcome))
            .containsExactly(null, DismissOutcome.Dismissed(1L)).inOrder()
    }

    @Test
    fun `a snooze override moves the snooze to the minutes the intent asked for`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7, snoozeMinutes = 10)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sevenToday)

        harness.engine.snooze(1L, minutesOverride = 5)

        assertThat(harness.states.state(1L).snoozedUntil).isEqualTo(sevenToday + 5.minutes)
    }

    @Test
    fun `no override snoozes by the alarm's own resolved length`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7, snoozeMinutes = 10)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sevenToday)

        harness.engine.snooze(1L, minutesOverride = null)

        assertThat(harness.states.state(1L).snoozedUntil).isEqualTo(sevenToday + 10.minutes)
    }

    @Test
    fun `a snooze override is never persisted, in the row or in the preferences`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7)
        harness.settings.setSnoozeMinutes(10)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sevenToday)
        val before = harness.alarmDao.stored

        harness.engine.snooze(1L, minutesOverride = 5)

        assertThat(listOf(harness.alarmDao.stored, harness.settings.currentDefaults().snoozeMinutes))
            .containsExactly(before, 10).inOrder()
    }

    @Test
    fun `an override buys no extra snooze past the limit`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7, snoozeMinutes = 10, snoozeLimit = 0)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sevenToday)

        val outcome = harness.engine.snooze(1L, minutesOverride = 5)

        assertThat(
            listOf(outcome, harness.states.state(1L).ringingSince, harness.ring.events.last()),
        ).containsExactly(SnoozeOutcome.LimitReached(1L), null, RingEvent.Stopped(1L)).inOrder()
    }

    @Test
    fun `the old one-argument snooze still means the alarm's own length`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, snoozeMinutes = 10)
            harness.engine.reschedule()
            harness.givenRinging(alarmId = 1L, at = sevenToday)

            harness.engine.snooze(1L)

            assertThat(harness.states.state(1L).snoozedUntil).isEqualTo(sevenToday + 10.minutes)
        }

    @Test
    fun `a transient one-shot alarm is deleted when its ring is dismissed`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, deleteAfterUse = true)
            harness.engine.reschedule()
            harness.givenRinging(alarmId = 1L, at = sevenToday)

            harness.engine.dismiss(1L)

            assertThat(harness.alarmDao.stored).isEmpty()
            assertThat(harness.stateDao.stored).isEmpty()
        }

    @Test
    fun `a transient repeating alarm survives its dismissal`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY, deleteAfterUse = true)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sevenToday)

        harness.engine.dismiss(1L)

        assertThat(harness.alarms.find(1L)?.enabled).isTrue()
    }

    @Test
    fun `an ordinary one-shot alarm is still disabled rather than deleted`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.engine.reschedule()
            harness.givenRinging(alarmId = 1L, at = sevenToday)

            harness.engine.dismiss(1L)

            assertThat(harness.alarms.find(1L)?.enabled).isFalse()
        }

    @Test
    fun `a transient alarm nobody answered is deleted by the auto-silence backstop`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7, deleteAfterUse = true)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sevenToday)
        harness.wallClock.instant = sevenToday + ClockDefaults().alarmSilenceAfter

        harness.engine.onAutoSilence(1L)

        assertThat(harness.alarmDao.stored).isEmpty()
    }

    @Test
    fun `a transient alarm the resolver would disable is deleted instead`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(
                tempDir,
                now = instantAt(BERLIN, "2026-06-10T05:00"),
            )
            harness.givenAlarm(id = 1L, hour = 7, skipNextOccurrence = true, deleteAfterUse = true)

            harness.engine.reschedule()

            assertThat(harness.alarmDao.stored).isEmpty()
        }

    @Test
    fun `reading the upcoming list never deletes a transient alarm`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, deleteAfterUse = true)
            harness.engine.reschedule()
            val writesBefore = harness.stateDao.writes

            harness.engine.upcoming(harness.ticker.ticks(30.seconds)).test {
                awaitItem()
                harness.ticker.tick()
                awaitItem()
                harness.ticker.tick()
                awaitItem()
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(harness.alarmDao.stored).hasSize(1)
            assertThat(harness.stateDao.writes).isEqualTo(writesBefore)
        }
}
