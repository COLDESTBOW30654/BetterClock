package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.NEW_YORK
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.instantAt
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** What the surfaces say about a date or a pause, which must never outlive what it describes. */
class AlarmScheduleTest {

    private val june18 = LocalDate.of(2026, 6, 18)

    @Test
    fun `a scheduled date is shown while its occurrence is ahead`() {
        val alarm = alarmAt(hour = 7).copy(scheduledDate = june18)

        assertThat(AlarmSchedule.upcomingDate(alarm, instantAt(BERLIN, "2026-06-18T06:59"), BERLIN))
            .isEqualTo(june18)
    }

    @Test
    fun `a scheduled date is no longer shown once its occurrence has come`() {
        val alarm = alarmAt(hour = 7).copy(scheduledDate = june18)

        assertThat(AlarmSchedule.upcomingDate(alarm, instantAt(BERLIN, "2026-06-18T07:00"), BERLIN)).isNull()
        assertThat(AlarmSchedule.upcomingDate(alarm, instantAt(BERLIN, "2026-06-20T07:00"), BERLIN)).isNull()
    }

    @Test
    fun `a repeating alarm has no scheduled date to show`() {
        val alarm = alarmAt(hour = 7, repeatDays = RepeatDays.WEEKDAYS).copy(scheduledDate = june18)

        assertThat(AlarmSchedule.upcomingDate(alarm, instantAt(BERLIN, "2026-06-10T06:00"), BERLIN)).isNull()
    }

    @Test
    fun `a pause is shown up to and including its last day`() {
        val pause = PauseRange(LocalDate.of(2026, 6, 10), june18)
        val alarm = alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY).copy(pause = pause)

        assertThat(AlarmSchedule.currentPause(alarm, instantAt(BERLIN, "2026-06-01T12:00"), BERLIN)).isEqualTo(pause)
        assertThat(AlarmSchedule.currentPause(alarm, instantAt(BERLIN, "2026-06-18T23:59"), BERLIN)).isEqualTo(pause)
        assertThat(AlarmSchedule.currentPause(alarm, instantAt(BERLIN, "2026-06-19T00:00"), BERLIN)).isNull()
    }

    @Test
    fun `a one-shot alarm has no pause to show`() {
        val alarm = alarmAt(hour = 7).copy(pause = PauseRange(june18, june18))

        assertThat(AlarmSchedule.currentPause(alarm, instantAt(BERLIN, "2026-06-10T06:00"), BERLIN)).isNull()
    }

    @Test
    fun `the earliest schedulable date is today while the time is still ahead`() {
        val earliest = AlarmSchedule.earliestDate(TimeOfDay(7, 0), instantAt(BERLIN, "2026-06-10T06:00"), BERLIN)

        assertThat(earliest).isEqualTo(LocalDate.of(2026, 6, 10))
    }

    @Test
    fun `the earliest schedulable date is tomorrow once today's time has gone by`() {
        val earliest = AlarmSchedule.earliestDate(TimeOfDay(7, 0), instantAt(BERLIN, "2026-06-10T07:00"), BERLIN)

        assertThat(earliest).isEqualTo(LocalDate.of(2026, 6, 11))
    }

    @Test
    fun `today is the local date in the given zone`() {
        val lateInBerlin = instantAt(BERLIN, "2026-06-10T01:00")

        assertThat(AlarmSchedule.today(lateInBerlin, BERLIN)).isEqualTo(LocalDate.of(2026, 6, 10))
        assertThat(AlarmSchedule.today(lateInBerlin, NEW_YORK)).isEqualTo(LocalDate.of(2026, 6, 9))
    }
}
