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
    fun `an equal bedtime and wake time is a whole day, back to back`() {
        val always = everyNight.copy(wakeTime = TimeOfDay(23, 0))

        val window = BedtimeSchedule.activeWindow(always, instantAt(BERLIN, "2026-06-10T22:00"), BERLIN)

        assertThat(window?.start).isEqualTo(offsetInstant("2026-06-09T23:00+02:00"))
        assertThat(window?.end).isEqualTo(offsetInstant("2026-06-10T23:00+02:00"))
        assertThat(BedtimeSchedule.activeWindow(always, instantAt(BERLIN, "2026-06-10T23:00"), BERLIN)).isNotNull()
    }

    @Test
    fun `a fall-back night is an hour longer, by the wall clock`() {
        // Berlin falls back on 2026-10-25 at 03:00.
        val window = BedtimeSchedule.windowOn(everyNight, java.time.LocalDate.of(2026, 10, 24), BERLIN)!!

        assertThat(window.end - window.start).isEqualTo(9.hours)
        assertThat(window.end).isEqualTo(offsetInstant("2026-10-25T07:00+01:00"))
    }

    @Test
    fun `no nights means nothing to schedule`() {
        val none = everyNight.copy(days = RepeatDays.NONE)

        assertThat(BedtimeSchedule.nextEvent(none, instantAt(BERLIN, "2026-06-10T12:00"), BERLIN)).isNull()
    }
}
