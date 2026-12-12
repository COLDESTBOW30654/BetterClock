package de.jeanlucmakiola.clockula.domain.bedtime

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** 2026-06-10 is a Wednesday. */
class BedtimeScheduleTest {

    private val everyNight = BedtimeSettings(
        enabled = true,
        bedtime = TimeOfDay(23, 0),
        wakeTime = TimeOfDay(7, 0),
    )

    @Test
    fun `a wake time before the bedtime is the next morning`() {
        val window = BedtimeSchedule.activeWindow(everyNight, instantAt(BERLIN, "2026-06-11T02:00"), BERLIN)

        assertThat(window).isEqualTo(
            BedtimeWindow(offsetInstant("2026-06-10T23:00+02:00"), offsetInstant("2026-06-11T07:00+02:00")),
        )
    }

    @Test
    fun `a wake time after the bedtime is the same day`() {
        val earlyNap = everyNight.copy(bedtime = TimeOfDay(1, 0), wakeTime = TimeOfDay(6, 0))

        val window = BedtimeSchedule.activeWindow(earlyNap, instantAt(BERLIN, "2026-06-10T03:00"), BERLIN)

        assertThat(window?.start).isEqualTo(offsetInstant("2026-06-10T01:00+02:00"))
        assertThat(window?.end).isEqualTo(offsetInstant("2026-06-10T06:00+02:00"))
    }

    @Test
    fun `daytime is outside every window`() {
        assertThat(BedtimeSchedule.activeWindow(everyNight, instantAt(BERLIN, "2026-06-10T12:00"), BERLIN)).isNull()
    }

    @Test
    fun `the wake time itself is already outside the window`() {
        assertThat(BedtimeSchedule.activeWindow(everyNight, instantAt(BERLIN, "2026-06-11T07:00"), BERLIN)).isNull()
    }

    @Test
    fun `a disabled schedule is never active and schedules nothing`() {
        val off = everyNight.copy(enabled = false)
        val night = instantAt(BERLIN, "2026-06-11T02:00")

        assertThat(BedtimeSchedule.activeWindow(off, night, BERLIN)).isNull()
        assertThat(BedtimeSchedule.nextEvent(off, night, BERLIN)).isNull()
    }

    @Test
    fun `the days are the nights a window starts on`() {
        val fridays = everyNight.copy(days = RepeatDays.of(DayOfWeek.FRIDAY))

        // Saturday 02:00 belongs to Friday night.
        assertThat(BedtimeSchedule.activeWindow(fridays, instantAt(BERLIN, "2026-06-13T02:00"), BERLIN)).isNotNull()
        // Thursday 02:00 would belong to Wednesday night, which is not one.
        assertThat(BedtimeSchedule.activeWindow(fridays, instantAt(BERLIN, "2026-06-11T02:00"), BERLIN)).isNull()
        assertThat(BedtimeSchedule.nextWindow(fridays, instantAt(BERLIN, "2026-06-10T12:00"), BERLIN)?.start)
            .isEqualTo(offsetInstant("2026-06-12T23:00+02:00"))
    }

    @Test
    fun `in the daytime the next event is bedtime`() {
        assertThat(BedtimeSchedule.nextEvent(everyNight, instantAt(BERLIN, "2026-06-10T12:00"), BERLIN))
            .isEqualTo(offsetInstant("2026-06-10T23:00+02:00"))
    }

    @Test
    fun `at night the next event is the wake time`() {
        assertThat(BedtimeSchedule.nextEvent(everyNight, instantAt(BERLIN, "2026-06-11T02:00"), BERLIN))
            .isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))
    }

    @Test
    fun `a reminder comes before bedtime, then bedtime itself`() {
        val reminded = everyNight.copy(reminderMinutes = 30)

        assertThat(BedtimeSchedule.nextEvent(reminded, instantAt(BERLIN, "2026-06-10T12:00"), BERLIN))
            .isEqualTo(offsetInstant("2026-06-10T22:30+02:00"))
        assertThat(BedtimeSchedule.nextEvent(reminded, instantAt(BERLIN, "2026-06-10T22:30"), BERLIN))
            .isEqualTo(offsetInstant("2026-06-10T23:00+02:00"))
    }

    @Test
    fun `a reminder is due between its time and bedtime only`() {
        val reminded = everyNight.copy(reminderMinutes = 30)

        assertThat(BedtimeSchedule.dueReminder(reminded, instantAt(BERLIN, "2026-06-10T22:29"), BERLIN)).isNull()
        assertThat(BedtimeSchedule.dueReminder(reminded, instantAt(BERLIN, "2026-06-10T22:30"), BERLIN)?.start)
            .isEqualTo(offsetInstant("2026-06-10T23:00+02:00"))
        assertThat(BedtimeSchedule.dueReminder(reminded, instantAt(BERLIN, "2026-06-10T23:05"), BERLIN)).isNull()
        assertThat(BedtimeSchedule.dueReminder(everyNight, instantAt(BERLIN, "2026-06-10T22:45"), BERLIN)).isNull()
    }

    @Test
    fun `an equal bedtime and wake time is no window, never one that never ends`() {
        val same = everyNight.copy(wakeTime = TimeOfDay(23, 0))

        assertThat(BedtimeSchedule.activeWindow(same, instantAt(BERLIN, "2026-06-10T23:30"), BERLIN)).isNull()
        assertThat(BedtimeSchedule.nextEvent(same, instantAt(BERLIN, "2026-06-10T12:00"), BERLIN)).isNull()
    }

    @Test
    fun `a fall-back night is an hour longer, by the wall clock`() {
        // Berlin falls back on 2026-10-25 at 03:00.
        val window = BedtimeSchedule.windowOn(everyNight, java.time.LocalDate.of(2026, 10, 24), BERLIN)!!

        assertThat(window.end - window.start).isEqualTo(9.hours)
        assertThat(window.end).isEqualTo(offsetInstant("2026-10-25T07:00+01:00"))
    }

    @Test
    fun `a bedtime in a spring-forward gap keeps its same-night wake time`() {
        // Berlin springs forward on 2026-03-29: 02:30 does not exist. That is
        // the small hours of Saturday 28's night.
        val nightShift = everyNight.copy(bedtime = TimeOfDay(2, 30), wakeTime = TimeOfDay(3, 15))

        assertThat(BedtimeSchedule.windowOn(nightShift, java.time.LocalDate.of(2026, 3, 28), BERLIN)).isNull()
        val ordinary = BedtimeSchedule.windowOn(nightShift, java.time.LocalDate.of(2026, 3, 29), BERLIN)!!
        assertThat(ordinary.end - ordinary.start).isEqualTo(45.minutes)
    }

    @Test
    fun `a bedtime after midnight belongs to the evening before`() {
        // Sunday to Thursday nights, 00:30 to 07:00. 2026-06-12 is a Friday.
        val schoolNights = everyNight.copy(
            bedtime = TimeOfDay(0, 30),
            days = RepeatDays.of(
                DayOfWeek.SUNDAY,
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
            ),
        )

        // Thursday night: Friday 00:30.
        assertThat(BedtimeSchedule.activeWindow(schoolNights, instantAt(BERLIN, "2026-06-12T01:00"), BERLIN))
            .isNotNull()
        // Friday night: Saturday 00:30, not one.
        assertThat(BedtimeSchedule.activeWindow(schoolNights, instantAt(BERLIN, "2026-06-13T01:00"), BERLIN))
            .isNull()
        // From Friday afternoon, the next is Sunday night: Monday 00:30.
        assertThat(BedtimeSchedule.nextWindow(schoolNights, instantAt(BERLIN, "2026-06-12T15:00"), BERLIN)?.start)
            .isEqualTo(offsetInstant("2026-06-15T00:30+02:00"))
    }

    @Test
    fun `a day sleeper's morning bedtime stays on the day picked`() {
        val daySleep = everyNight.copy(
            bedtime = TimeOfDay(8, 0),
            wakeTime = TimeOfDay(16, 0),
            days = RepeatDays.of(DayOfWeek.MONDAY),
        )

        // 2026-06-15 is a Monday.
        assertThat(BedtimeSchedule.activeWindow(daySleep, instantAt(BERLIN, "2026-06-15T09:00"), BERLIN))
            .isNotNull()
    }

    @Test
    fun `no nights means nothing to schedule`() {
        val none = everyNight.copy(days = RepeatDays.NONE)

        assertThat(BedtimeSchedule.nextEvent(none, instantAt(BERLIN, "2026-06-10T12:00"), BERLIN)).isNull()
    }
}
