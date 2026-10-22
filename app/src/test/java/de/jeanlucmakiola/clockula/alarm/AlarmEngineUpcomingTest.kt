package de.jeanlucmakiola.clockula.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRing
import de.jeanlucmakiola.clockula.domain.alarm.DismissOutcome
import de.jeanlucmakiola.clockula.domain.alarm.FireOutcome
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotices
import de.jeanlucmakiola.clockula.testing.RingEvent
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.ringState
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The upcoming-alarm notification (#16). The harness starts at 05:00 Berlin, so
 * a 06:30 alarm is inside the two-hour window and an 08:00 one is not yet.
 */
class AlarmEngineUpcomingTest {

    private val sixThirty = offsetInstant("2026-06-10T06:30+02:00")
    private val eight = offsetInstant("2026-06-10T08:00+02:00")
    private val sixThirtyTomorrow = offsetInstant("2026-06-11T06:30+02:00")

    @Test
    fun `a reschedule notices the alarm in its window and wakes for the next window`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30)
            harness.givenAlarm(id = 2L, hour = 8)

            harness.engine.reschedule()

            assertThat(harness.notifier.upcoming.map { it.alarm.id to it.fireAt }).containsExactly(1L to sixThirty)
            assertThat(harness.scheduler.upcomingCheck).isEqualTo(eight - UpcomingNotices.LEAD)
            // The real slot is the earliest alarm, as it always was.
            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirty)
        }

    @Test
    fun `the window opening posts the later alarm's notice too`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 6, minute = 30)
        harness.givenAlarm(id = 2L, hour = 8)
        harness.engine.reschedule()

        harness.wallClock.instant = eight - UpcomingNotices.LEAD
        harness.engine.onUpcomingWindow()

        assertThat(harness.notifier.upcoming.map { it.alarm.id }).containsExactly(1L, 2L).inOrder()
        // Next: the first notice's alarm, gone by.
        assertThat(harness.scheduler.upcomingCheck).isEqualTo(sixThirty + AlarmRing.FIRE_GRACE)
    }

    @Test
    fun `dismissing a repeating alarm's notice skips today and leaves it on`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()

            val outcome = harness.engine.dismissUpcomingOccurrence(1L, sixThirty)

            val alarm = harness.alarms.find(1L)!!
            assertThat(outcome).isEqualTo(DismissOutcome.SkippedNext(1L))
            assertThat(alarm.enabled).isTrue()
            assertThat(alarm.skipNextOccurrence).isTrue()
            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirtyTomorrow)
            assertThat(harness.notifier.upcoming).isEmpty()
            // Back once the skipped occurrence has gone by, to spend the skip.
            assertThat(harness.scheduler.upcomingCheck).isEqualTo(sixThirty + AlarmRing.FIRE_GRACE)
            harness.wallClock.instant = sixThirty + AlarmRing.FIRE_GRACE
            harness.engine.onUpcomingWindow()
            assertThat(harness.alarms.find(1L)!!.skipNextOccurrence).isFalse()
            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirtyTomorrow)
        }

    @Test
    fun `dismissing a one-shot alarm's notice switches it off`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 6, minute = 30)
        harness.engine.reschedule()

        val outcome = harness.engine.dismissUpcomingOccurrence(1L, sixThirty)

        assertThat(outcome).isEqualTo(DismissOutcome.Disabled(1L))
        assertThat(harness.alarms.find(1L)!!.enabled).isFalse()
        assertThat(harness.scheduler.next).isNull()
        assertThat(harness.notifier.upcoming).isEmpty()
        assertThat(harness.scheduler.upcomingCheck).isNull()
    }

    @Test
    fun `a Dismiss that lands once the alarm is ringing dismisses nothing`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()
            harness.givenRinging(alarmId = 1L, at = sixThirty)

            val outcome = harness.engine.dismissUpcomingOccurrence(1L, sixThirty)

            // The ring screen and its challenge own a ringing alarm.
            assertThat(outcome).isEqualTo(DismissOutcome.Stale)
            assertThat(harness.states.state(1L).ringingSince).isEqualTo(sixThirty)
            assertThat(harness.ring.events.last()).isEqualTo(RingEvent.Started(1L))
            assertThat(harness.alarms.find(1L)!!.skipNextOccurrence).isFalse()
        }

    @Test
    fun `a Dismiss for an occurrence the alarm no longer has dismisses nothing`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30)
            harness.engine.reschedule()

            val outcome = harness.engine.dismissUpcomingOccurrence(1L, eight)

            assertThat(outcome).isEqualTo(DismissOutcome.Stale)
            assertThat(harness.alarms.find(1L)!!.enabled).isTrue()
            assertThat(harness.notifier.upcoming.map { it.alarm.id }).containsExactly(1L)
        }

    @Test
    fun `an unknown alarm is not found`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)

        assertThat(harness.engine.dismissUpcomingOccurrence(9L, sixThirty)).isEqualTo(DismissOutcome.NotFound)
    }

    @Test
    fun `the notice goes when the alarm fires, and a snooze does not bring it back`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30)
            harness.engine.reschedule()

            harness.givenRinging(alarmId = 1L, at = sixThirty)
            assertThat(harness.notifier.upcoming).isEmpty()

            harness.engine.snooze(1L)
            assertThat(harness.notifier.upcoming).isEmpty()
        }

    @Test
    fun `switching the alarm off takes its notice away`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 6, minute = 30)
        harness.engine.reschedule()

        harness.alarms.setEnabled(1L, false)
        harness.engine.reschedule()

        assertThat(harness.notifier.upcoming).isEmpty()
        assertThat(harness.scheduler.upcomingCheck).isNull()
    }

    @Test
    fun `a failing notification never costs the alarm its ring`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 6, minute = 30, repeatDays = RepeatDays.EVERY_DAY)
        harness.notifier.failUpcoming = true

        harness.engine.reschedule()
        harness.wallClock.instant = sixThirty
        val outcome = harness.engine.onFire(1L, sixThirty)

        assertThat(outcome).isEqualTo(FireOutcome.Ringing(1L))
        assertThat(harness.ring.events).containsExactly(RingEvent.Started(1L))
        assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirtyTomorrow)
    }

    @Test
    fun `a fire already on its way when the notice was dismissed does not ring`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()
            harness.engine.dismissUpcomingOccurrence(1L, sixThirty)

            // The broadcast for 06:30 was sent before the skip was armed.
            harness.wallClock.instant = sixThirty
            val outcome = harness.engine.onFire(1L, sixThirty)

            assertThat(outcome).isEqualTo(FireOutcome.Ignored)
            assertThat(harness.ring.events).isEmpty()
            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirtyTomorrow)
            // The skip is spent on the one occurrence once its grace is over,
            // not on tomorrow's.
            harness.wallClock.instant = sixThirty + AlarmRing.FIRE_GRACE
            harness.engine.onUpcomingWindow()
            assertThat(harness.alarms.find(1L)!!.skipNextOccurrence).isFalse()
            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirtyTomorrow)
        }

    @Test
    fun `a Dismiss once the occurrence is due belongs to the fire, not the notice`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()

            // Inside the fire grace, with the fire itself running late.
            harness.wallClock.instant = sixThirty + 1.minutes
            val outcome = harness.engine.dismissUpcomingOccurrence(1L, sixThirty)

            assertThat(outcome).isEqualTo(DismissOutcome.Stale)
            assertThat(harness.alarms.find(1L)!!.skipNextOccurrence).isFalse()
        }

    @Test
    fun `a switched-off alarm has nothing to dismiss`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 6, minute = 30, enabled = false)

        assertThat(harness.engine.dismissUpcomingOccurrence(1L, sixThirty)).isEqualTo(DismissOutcome.NotFound)
    }

    @Test
    fun `a fire for the dismissed occurrence is refused even after another reschedule`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 6, minute = 30, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()
            harness.engine.dismissUpcomingOccurrence(1L, sixThirty)

            // Another entry point reschedules inside the fire grace, before the
            // fire already on its way is processed: the skip is not spent yet.
            harness.wallClock.instant = sixThirty + 30.seconds
            harness.engine.reschedule()
            val outcome = harness.engine.onFire(1L, sixThirty)

            assertThat(outcome).isEqualTo(FireOutcome.Ignored)
            assertThat(harness.ring.events).isEmpty()
        }

    @Test
    fun `a handled occurrence a clock moved backwards re-armed still rings`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 6, minute = 30, repeatDays = RepeatDays.EVERY_DAY)
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = sixThirty)
        harness.engine.dismiss(1L)

        // The clock is set back under the dismissed alarm; the resolver re-arms it.
        harness.wallClock.instant = sixThirty - 15.minutes
        harness.engine.onSystemTimeOrZoneChanged()
        assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirty)

        harness.wallClock.instant = sixThirty
        assertThat(harness.engine.onFire(1L, sixThirty)).isEqualTo(FireOutcome.Ringing(1L))
    }

    @Test
    fun `an old skip gone by but not yet spent does not swallow the new dismissal`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(
                id = 1L,
                hour = 6,
                minute = 30,
                repeatDays = RepeatDays.EVERY_DAY,
                skipNextOccurrence = true,
            )
            // Yesterday's skip, never spent because nothing rescheduled since.
            harness.states.save(ringState(alarmId = 1L, skippedOccurrence = offsetInstant("2026-06-09T06:30+02:00")))

            val outcome = harness.engine.dismissUpcomingOccurrence(1L, sixThirty)

            assertThat(outcome).isEqualTo(DismissOutcome.SkippedNext(1L))
            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sixThirtyTomorrow)
        }
}
