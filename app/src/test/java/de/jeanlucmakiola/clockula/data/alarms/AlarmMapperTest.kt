package de.jeanlucmakiola.clockula.data.alarms

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.fullAlarm
import de.jeanlucmakiola.clockula.testing.fullAlarmEntity
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.time.Instant

/**
 * The mapper is the single place a corrupt row is made harmless: reads degrade,
 * they never throw, because a throw inside a cursor read is a crashed list.
 */
class AlarmMapperTest {

    @Test
    fun `a fully populated row maps field by field`() {
        val alarm = AlarmMapper.toDomain(fullAlarmEntity())

        assertThat(alarm).isEqualTo(
            Alarm(
                id = 42L,
                time = TimeOfDay(7, 5),
                label = "Gym",
                enabled = true,
                repeatDays = RepeatDays.WEEKDAYS,
                skipNextOccurrence = true,
                ringtoneUri = "content://media/42",
                vibrate = false,
                snoozeMinutes = 7,
                snoozeLimit = 2,
                volumeRampSeconds = 30,
                dismissChallenge = DismissChallenge.MATH,
                createdAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
                updatedAt = Instant.fromEpochMilliseconds(1_700_000_060_000L),
                deleteAfterUse = false,
            ),
        )
    }

    @Test
    fun `a row round-trips through the domain model`() {
        val entity = fullAlarmEntity()

        assertThat(AlarmMapper.toEntity(AlarmMapper.toDomain(entity))).isEqualTo(entity)
    }

    @Test
    fun `an alarm round-trips through the entity`() {
        val alarm = fullAlarm()

        assertThat(AlarmMapper.toDomain(AlarmMapper.toEntity(alarm))).isEqualTo(alarm)
    }

    @Test
    fun `an unknown dismiss challenge degrades to none`() {
        val entity = fullAlarmEntity().copy(dismissChallenge = "TELEPORT")

        assertThat(AlarmMapper.toDomain(entity).dismissChallenge).isEqualTo(DismissChallenge.NONE)
    }

    @Test
    fun `an absent dismiss challenge stays absent`() {
        val entity = fullAlarmEntity().copy(dismissChallenge = null)

        assertThat(AlarmMapper.toDomain(entity).dismissChallenge).isNull()
    }

    @Test
    fun `an empty dismiss challenge degrades to none`() {
        val entity = fullAlarmEntity().copy(dismissChallenge = "")

        assertThat(AlarmMapper.toDomain(entity).dismissChallenge).isEqualTo(DismissChallenge.NONE)
    }

    @Test
    fun `a corrupt repeat mask is sanitised`() {
        val entity = fullAlarmEntity().copy(repeatDays = 255)

        assertThat(AlarmMapper.toDomain(entity).repeatDays.mask).isEqualTo(127)
    }

    @Test
    fun `an out-of-range time is clamped rather than thrown`() {
        val entity = fullAlarmEntity().copy(hour = 25, minute = 88)

        assertThat(AlarmMapper.toDomain(entity).time).isEqualTo(TimeOfDay(23, 59))
    }

    @Test
    fun `a blank ringtone uri reads as absent`() {
        val entity = fullAlarmEntity().copy(ringtoneUri = "")

        assertThat(AlarmMapper.toDomain(entity).ringtoneUri).isNull()
    }

    @Test
    fun `a draft becomes a new row stamped with the given instant`() {
        val draft = AlarmDraft(TimeOfDay(6, 0), label = "Work", repeatDays = RepeatDays.WEEKDAYS)

        val entity = AlarmMapper.toEntity(draft, T0)

        assertThat(entity).isEqualTo(
            AlarmEntity(
                id = 0L,
                hour = 6,
                minute = 0,
                label = "Work",
                enabled = true,
                repeatDays = 31,
                skipNextOccurrence = false,
                ringtoneUri = null,
                vibrate = null,
                snoozeMinutes = null,
                snoozeLimit = null,
                volumeRampSeconds = null,
                dismissChallenge = null,
                createdAt = T0.toEpochMilliseconds(),
                updatedAt = T0.toEpochMilliseconds(),
            ),
        )
    }
    @Test
    fun `the silent sentinel round-trips, because blank-to-null does not eat it`() {
        val entity = fullAlarmEntity().copy(ringtoneUri = Ringtones.SILENT_URI)

        val roundTripped = AlarmMapper.toEntity(AlarmMapper.toDomain(entity))

        assertThat(roundTripped.ringtoneUri).isEqualTo(Ringtones.SILENT_URI)
    }

    @Test
    fun `a transient row reads back as a transient alarm`() {
        val alarm = AlarmMapper.toDomain(fullAlarmEntity().copy(deleteAfterUse = true))

        assertThat(alarm.deleteAfterUse).isTrue()
    }

    @Test
    fun `a transient alarm writes the column back`() {
        val entity = AlarmMapper.toEntity(fullAlarm().copy(deleteAfterUse = true))

        assertThat(entity.deleteAfterUse).isTrue()
    }

    @Test
    fun `a draft carries the flag, and an ordinary draft does not`() {
        val flags = listOf(
            AlarmMapper.toEntity(AlarmDraft(TimeOfDay(6, 0), deleteAfterUse = true), T0).deleteAfterUse,
            AlarmMapper.toEntity(AlarmDraft(TimeOfDay(6, 0)), T0).deleteAfterUse,
        )

        assertThat(flags).containsExactly(true, false).inOrder()
    }

    // --- v4: the scheduled date and the pause (#21) ---

    @Test
    fun `a scheduled date round-trips as an epoch day`() {
        val alarm = fullAlarm().copy(
            repeatDays = RepeatDays.NONE,
            repeatRule = de.jeanlucmakiola.clockula.domain.repeat.RepeatRule.Once,
            scheduledDate = LocalDate.of(2026, 10, 28),
        )

        val entity = AlarmMapper.toEntity(alarm)

        assertThat(entity.scheduledDate).isEqualTo(LocalDate.of(2026, 10, 28).toEpochDay())
        assertThat(AlarmMapper.toDomain(entity)).isEqualTo(alarm)
    }

    @Test
    fun `a pause round-trips as two epoch days`() {
        val pause = PauseRange(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 28))
        val alarm = fullAlarm().copy(pause = pause)

        val entity = AlarmMapper.toEntity(alarm)

        assertThat(listOf(entity.pauseStart, entity.pauseEnd))
            .containsExactly(pause.start.toEpochDay(), pause.end.toEpochDay()).inOrder()
        assertThat(AlarmMapper.toDomain(entity)).isEqualTo(alarm)
    }

    @Test
    fun `a row written before v4 has no date and no pause`() {
        val alarm = AlarmMapper.toDomain(fullAlarmEntity())

        assertThat(alarm.scheduledDate).isNull()
        assertThat(alarm.pause).isNull()
    }

    @Test
    fun `a date on a repeating alarm and a pause on a one-shot read as absent`() {
        val day = LocalDate.of(2026, 10, 28).toEpochDay()
        val repeating = fullAlarmEntity().copy(repeatDays = 31, scheduledDate = day)
        val oneShot = fullAlarmEntity().copy(repeatDays = 0, pauseStart = day, pauseEnd = day)

        assertThat(AlarmMapper.toDomain(repeating).scheduledDate).isNull()
        assertThat(AlarmMapper.toDomain(oneShot).pause).isNull()
    }

    @Test
    fun `corrupt dates degrade rather than throw`() {
        val huge = fullAlarmEntity().copy(repeatDays = 0, scheduledDate = Long.MAX_VALUE)
        val halfPause = fullAlarmEntity().copy(pauseStart = LocalDate.of(2026, 10, 26).toEpochDay(), pauseEnd = null)
        val backwards = fullAlarmEntity().copy(
            pauseStart = LocalDate.of(2026, 10, 28).toEpochDay(),
            pauseEnd = LocalDate.of(2026, 10, 26).toEpochDay(),
        )

        assertThat(AlarmMapper.toDomain(huge).scheduledDate).isNull()
        assertThat(AlarmMapper.toDomain(halfPause).pause).isNull()
        assertThat(AlarmMapper.toDomain(backwards).pause)
            .isEqualTo(PauseRange(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 28)))
    }
}
