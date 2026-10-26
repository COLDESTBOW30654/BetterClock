package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.ringState
import org.junit.jupiter.api.Test

/** What an Undo puts back, and the one rule that matters: never a stale ring. */
class AlarmDeletionTest {

    private val seven = offsetInstant("2026-06-10T07:00+02:00")
    private val tenPast = offsetInstant("2026-06-10T07:10+02:00")

    @Test
    fun `an idle alarm comes back exactly as it was`() {
        val alarm = alarmAt(hour = 7, label = "Gym", repeatDays = RepeatDays.WEEKDAYS, skipNextOccurrence = true)
        val state = ringState(handledOccurrence = seven)

        assertThat(AlarmDeletion.snapshot(alarm, state)).isEqualTo(DeletedAlarm(alarm, state))
    }

    @Test
    fun `a snoozed alarm comes back snoozed`() {
        val alarm = alarmAt(hour = 7)
        val state = ringState(snoozedUntil = tenPast, snoozeCount = 1, handledOccurrence = seven)

        assertThat(AlarmDeletion.snapshot(alarm, state)).isEqualTo(DeletedAlarm(alarm, state))
    }

    @Test
    fun `a ringing repeating alarm comes back with its cycle closed and its watermark kept`() {
        val alarm = alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY)
        val state = ringState(ringingSince = seven, snoozeCount = 2, handledOccurrence = seven)

        assertThat(AlarmDeletion.snapshot(alarm, state))
            .isEqualTo(DeletedAlarm(alarm, ringState(handledOccurrence = seven)))
    }

    @Test
    fun `a ringing one-shot comes back switched off, as a dismissal would leave it`() {
        val alarm = alarmAt(hour = 7)
        val state = ringState(ringingSince = seven, handledOccurrence = seven)

        assertThat(AlarmDeletion.snapshot(alarm, state))
            .isEqualTo(DeletedAlarm(alarm.copy(enabled = false), ringState(handledOccurrence = seven)))
    }

    @Test
    fun `a ringing transient one-shot has nothing to come back as`() {
        val alarm = alarmAt(hour = 7, deleteAfterUse = true)

        assertThat(AlarmDeletion.snapshot(alarm, ringState(ringingSince = seven))).isNull()
    }

    @Test
    fun `a transient alarm that is not ringing can still be undone`() {
        val alarm = alarmAt(hour = 7, deleteAfterUse = true)
        val state = ringState()

        assertThat(AlarmDeletion.snapshot(alarm, state)).isEqualTo(DeletedAlarm(alarm, state))
    }
}
