package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.NEW_YORK
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant

/**
 * A scheduled date (a floor) and a pause (a hole) on top of the plain
 * occurrence sequence (#21). Expectations are absolute instants with the
 * offset they should carry, as in [AlarmOccurrencesTest].
 */
class AlarmOccurrencesScheduleTest {

    private fun take(
        count: Int,
        hour: Int,
        minute: Int = 0,
        repeatDays: RepeatDays = RepeatDays.NONE,
        after: Instant,
        zone: ZoneId = BERLIN,
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
    ): List<Instant> = AlarmOccurrences
        .sequence(TimeOfDay(hour, minute), repeatDays, after, zone, notBefore, pause)
        .take(count)
        .toList()

    private fun next(
        hour: Int,
        minute: Int = 0,
        repeatDays: RepeatDays = RepeatDays.NONE,
        after: Instant,
        zone: ZoneId = BERLIN,
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
    ): Instant? = take(1, hour, minute, repeatDays, after, zone, notBefore, pause).firstOrNull()

    private fun date(iso: String): LocalDate = LocalDate.parse(iso)

    private fun pause(from: String, to: String) = PauseRange(date(from), date(to))

    // --- the scheduled date ---

    @Test
    fun `a scheduled date in the future is the first occurrence`() {
        val result = next(hour = 7, after = instantAt(BERLIN, "2026-06-10T06:00"), notBefore = date("2026-06-18"))

        assertThat(result).isEqualTo(offsetInstant("2026-06-18T07:00+02:00"))
    }

    @Test
    fun `a date scheduled for today rings today while the time is still ahead`() {
        val result = next(hour = 7, after = instantAt(BERLIN, "2026-06-10T06:00"), notBefore = date("2026-06-10"))

        assertThat(result).isEqualTo(offsetInstant("2026-06-10T07:00+02:00"))
    }

    @Test
    fun `a date that went by unrung behaves as a plain one-shot does`() {
        val after = instantAt(BERLIN, "2026-06-12T09:00")

        val scheduled = next(hour = 7, after = after, notBefore = date("2026-06-11"))
        val plain = next(hour = 7, after = after)

        assertThat(scheduled).isEqualTo(offsetInstant("2026-06-13T07:00+02:00"))
        assertThat(scheduled).isEqualTo(plain)
    }

    @Test
    fun `the occurrence after the scheduled one is the next day's, so the sequence never runs dry`() {
        val result = take(3, hour = 7, after = instantAt(BERLIN, "2026-06-10T06:00"), notBefore = date("2026-06-18"))

        assertThat(result).containsExactly(
            offsetInstant("2026-06-18T07:00+02:00"),
            offsetInstant("2026-06-19T07:00+02:00"),
            offsetInstant("2026-06-20T07:00+02:00"),
        ).inOrder()
    }

    @Test
    fun `a date scheduled on the spring-forward night rings at the end of the gap`() {
        val result = next(
            hour = 2,
            minute = 30,
            after = instantAt(BERLIN, "2026-03-20T12:00"),
            notBefore = date("2026-03-29"),
        )

        assertThat(result).isEqualTo(offsetInstant("2026-03-29T03:30+02:00"))
    }

    @Test
    fun `a date scheduled on the fall-back night rings once, at the earlier offset`() {
        val result = take(
            2,
            hour = 2,
            minute = 30,
            after = instantAt(BERLIN, "2026-10-20T12:00"),
            notBefore = date("2026-10-25"),
        )

        assertThat(result).containsExactly(
            offsetInstant("2026-10-25T02:30+02:00"),
            offsetInstant("2026-10-26T02:30+01:00"),
        ).inOrder()
    }

    @Test
    fun `a scheduled date is a local date of the zone the phone is in when it arrives`() {
        val after = instantAt(BERLIN, "2026-06-10T06:00")

        val inBerlin = next(hour = 7, after = after, zone = BERLIN, notBefore = date("2026-06-18"))
        val inNewYork = next(hour = 7, after = after, zone = NEW_YORK, notBefore = date("2026-06-18"))

        assertThat(inBerlin).isEqualTo(offsetInstant("2026-06-18T07:00+02:00"))
        assertThat(inNewYork).isEqualTo(offsetInstant("2026-06-18T07:00-04:00"))
    }

    @Test
    fun `a late-evening date crossing zones eastward still rings on its own local date`() {
        // 23:30 on the 18th in New York is already the 19th in Berlin; flying
        // to Berlin on the 15th moves the alarm to Berlin's 18th, 23:30.
        val after = instantAt(NEW_YORK, "2026-06-15T12:00")

        val result = next(hour = 23, minute = 30, after = after, zone = BERLIN, notBefore = date("2026-06-18"))

        assertThat(result).isEqualTo(offsetInstant("2026-06-18T23:30+02:00"))
    }

    // --- the pause ---

    @Test
    fun `a pause skips every day inside it and resumes on the day after`() {
        val result = take(
            3,
            hour = 7,
            repeatDays = RepeatDays.EVERY_DAY,
            after = instantAt(BERLIN, "2026-06-10T06:00"),
            pause = pause("2026-06-10", "2026-06-12"),
        )

        assertThat(result).containsExactly(
            offsetInstant("2026-06-13T07:00+02:00"),
            offsetInstant("2026-06-14T07:00+02:00"),
            offsetInstant("2026-06-15T07:00+02:00"),
        ).inOrder()
    }

    @Test
    fun `a pause ending on a Friday resumes a weekday alarm on Monday`() {
        // 2026-06-12 is a Friday.
        val result = next(
            hour = 7,
            repeatDays = RepeatDays.WEEKDAYS,
            after = instantAt(BERLIN, "2026-06-08T06:00"),
            pause = pause("2026-06-08", "2026-06-12"),
        )

        assertThat(result).isEqualTo(offsetInstant("2026-06-15T07:00+02:00"))
    }

    @Test
    fun `a pause still in the future leaves the occurrences before it alone`() {
        val result = take(
            4,
            hour = 7,
            repeatDays = RepeatDays.EVERY_DAY,
            after = instantAt(BERLIN, "2026-06-10T06:00"),
            pause = pause("2026-06-11", "2026-06-12"),
        )

        assertThat(result).containsExactly(
            offsetInstant("2026-06-10T07:00+02:00"),
            offsetInstant("2026-06-13T07:00+02:00"),
            offsetInstant("2026-06-14T07:00+02:00"),
            offsetInstant("2026-06-15T07:00+02:00"),
        ).inOrder()
    }

    @Test
    fun `a one-day pause skips exactly that day`() {
        val result = take(
            2,
            hour = 7,
            repeatDays = RepeatDays.EVERY_DAY,
            after = instantAt(BERLIN, "2026-06-10T06:00"),
            pause = pause("2026-06-10", "2026-06-10"),
        )

        assertThat(result).containsExactly(
            offsetInstant("2026-06-11T07:00+02:00"),
            offsetInstant("2026-06-12T07:00+02:00"),
        ).inOrder()
    }

    @Test
    fun `a pause that is over changes nothing`() {
        val after = instantAt(BERLIN, "2026-06-10T06:00")

        val paused = take(3, hour = 7, repeatDays = RepeatDays.EVERY_DAY, after = after, pause = pause("2026-06-01", "2026-06-05"))
        val plain = take(3, hour = 7, repeatDays = RepeatDays.EVERY_DAY, after = after)

        assertThat(paused).isEqualTo(plain)
    }

    @Test
    fun `a pause over the spring-forward night skips the shifted occurrence too`() {
        val result = next(
            hour = 2,
            minute = 30,
            repeatDays = RepeatDays.EVERY_DAY,
            after = instantAt(BERLIN, "2026-03-27T12:00"),
            pause = pause("2026-03-28", "2026-03-29"),
        )

        assertThat(result).isEqualTo(offsetInstant("2026-03-30T02:30+02:00"))
    }

    @Test
    fun `a pause ending the day before the spring-forward night resumes in the gap, shifted`() {
        val result = next(
            hour = 2,
            minute = 30,
            repeatDays = RepeatDays.EVERY_DAY,
            after = instantAt(BERLIN, "2026-03-27T12:00"),
            pause = pause("2026-03-27", "2026-03-28"),
        )

        assertThat(result).isEqualTo(offsetInstant("2026-03-29T03:30+02:00"))
    }

    @Test
    fun `a pause over the fall-back night yields neither of that night's two 02_30s`() {
        val result = take(
            2,
            hour = 2,
            minute = 30,
            repeatDays = RepeatDays.EVERY_DAY,
            after = instantAt(BERLIN, "2026-10-24T12:00"),
            pause = pause("2026-10-25", "2026-10-25"),
        )

        assertThat(result).containsExactly(
            offsetInstant("2026-10-26T02:30+01:00"),
            offsetInstant("2026-10-27T02:30+01:00"),
        ).inOrder()
    }

    @Test
    fun `a pause is in local dates, so a zone change moves its edges with the phone`() {
        val after = instantAt(BERLIN, "2026-06-10T06:00")
        val holiday = pause("2026-06-10", "2026-06-12")

        val inNewYork = next(hour = 7, repeatDays = RepeatDays.EVERY_DAY, after = after, zone = NEW_YORK, pause = holiday)

        assertThat(inNewYork).isEqualTo(offsetInstant("2026-06-13T07:00-04:00"))
    }

    @Test
    fun `a pause centuries long is jumped, not walked`() {
        val result = next(
            hour = 7,
            repeatDays = RepeatDays.EVERY_DAY,
            after = instantAt(BERLIN, "2026-06-10T06:00"),
            pause = pause("2026-06-10", "9999-12-30"),
        )

        assertThat(result).isEqualTo(offsetInstant("9999-12-31T07:00+01:00"))
    }

    @Test
    fun `a pause and a scheduled date together leave the first day that is neither`() {
        val result = next(
            hour = 7,
            after = instantAt(BERLIN, "2026-06-10T06:00"),
            notBefore = date("2026-06-12"),
            pause = pause("2026-06-11", "2026-06-13"),
        )

        assertThat(result).isEqualTo(offsetInstant("2026-06-14T07:00+02:00"))
    }

    @Test
    fun `firstDateFor is the day before the one the instant falls on`() {
        assertThat(AlarmOccurrences.firstDateFor(instantAt(BERLIN, "2026-06-10T00:30"), BERLIN))
            .isEqualTo(date("2026-06-09"))
        assertThat(AlarmOccurrences.firstDateFor(instantAt(BERLIN, "2026-06-10T00:30"), NEW_YORK))
            .isEqualTo(date("2026-06-08"))
    }
}
