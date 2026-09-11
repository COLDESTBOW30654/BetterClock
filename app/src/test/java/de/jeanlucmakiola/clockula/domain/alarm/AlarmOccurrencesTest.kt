package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.testing.APIA
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.LORD_HOWE
import de.jeanlucmakiola.clockula.testing.NEW_YORK
import de.jeanlucmakiola.clockula.testing.UTC_ZONE
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.localAt
import de.jeanlucmakiola.clockula.testing.offsetAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * The DST heart of the app. Every expectation here is written as an absolute
 * instant with the offset it should carry, so an assertion can never restate
 * the behaviour it is checking.
 */
class AlarmOccurrencesTest {

    private val daily = RepeatDays.NONE

    private fun nextFor(
        hour: Int,
        minute: Int,
        repeatDays: RepeatDays = daily,
        after: Instant,
        zone: ZoneId = BERLIN,
    ): Instant? = AlarmOccurrences.next(TimeOfDay(hour, minute), repeatDays, after, zone)

    private fun take(
        count: Int,
        hour: Int,
        minute: Int,
        repeatDays: RepeatDays = daily,
        after: Instant,
        zone: ZoneId = BERLIN,
    ): List<Instant> =
        AlarmOccurrences.sequence(TimeOfDay(hour, minute), repeatDays, after, zone).take(count).toList()

    private fun hasGapAt(zone: ZoneId, local: LocalDateTime): Boolean =
        zone.rules.getTransition(local)?.isGap == true

    // --- T1–T11: the plain calendar cases ---

    @Test
    fun `next is today when the time of day is still ahead`() {
        val after = instantAt(BERLIN, "2026-06-10T06:00")

        val next = nextFor(hour = 7, minute = 0, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-10T07:00+02:00"))
    }

    @Test
    fun `next rolls to tomorrow once today's time of day has gone by`() {
        val after = instantAt(BERLIN, "2026-06-10T08:00")

        val next = nextFor(hour = 7, minute = 0, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))
    }

    @Test
    fun `next is strictly after, so an after equal to the occurrence yields the following day`() {
        val after = offsetInstant("2026-06-10T07:00+02:00")

        val next = nextFor(hour = 7, minute = 0, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-11T07:00+02:00"))
    }

    @Test
    fun `next is today's occurrence when after is one millisecond before it`() {
        val after = offsetInstant("2026-06-10T07:00+02:00") - 1.milliseconds

        val next = nextFor(hour = 7, minute = 0, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-10T07:00+02:00"))
    }

    @Test
    fun `a weekday alarm asked on a Saturday lands on Monday`() {
        val after = instantAt(BERLIN, "2026-06-13T12:00") // a Saturday

        val next = nextFor(hour = 7, minute = 0, repeatDays = RepeatDays.WEEKDAYS, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-15T07:00+02:00"))
    }

    @Test
    fun `a weekday alarm asked on a Friday morning skips the weekend`() {
        val after = instantAt(BERLIN, "2026-06-12T09:00") // a Friday, after 07:00

        val next = nextFor(hour = 7, minute = 0, repeatDays = RepeatDays.WEEKDAYS, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-15T07:00+02:00"))
    }

    @Test
    fun `a Sunday-only alarm asked early on a Sunday fires today`() {
        val after = instantAt(BERLIN, "2026-06-14T06:00") // a Sunday

        val next = nextFor(hour = 7, minute = 0, repeatDays = RepeatDays.of(DayOfWeek.SUNDAY), after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-14T07:00+02:00"))
    }

    @Test
    fun `a Sunday-only alarm asked after its time waits a full week`() {
        val after = instantAt(BERLIN, "2026-06-14T08:00")

        val next = nextFor(hour = 7, minute = 0, repeatDays = RepeatDays.of(DayOfWeek.SUNDAY), after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-21T07:00+02:00"))
    }

    @Test
    fun `every day yields seven consecutive local days at the same local time`() {
        val after = instantAt(BERLIN, "2026-06-10T08:00")

        val week = take(7, hour = 7, minute = 0, repeatDays = RepeatDays.EVERY_DAY, after = after)

        assertThat(week.map { it.localAt(BERLIN) }).containsExactly(
            LocalDateTime.parse("2026-06-11T07:00"),
            LocalDateTime.parse("2026-06-12T07:00"),
            LocalDateTime.parse("2026-06-13T07:00"),
            LocalDateTime.parse("2026-06-14T07:00"),
            LocalDateTime.parse("2026-06-15T07:00"),
            LocalDateTime.parse("2026-06-16T07:00"),
            LocalDateTime.parse("2026-06-17T07:00"),
        ).inOrder()
    }

    @Test
    fun `a weekend alarm asked on a Wednesday lands on Saturday`() {
        val after = instantAt(BERLIN, "2026-06-10T12:00") // a Wednesday

        val next = nextFor(hour = 7, minute = 0, repeatDays = RepeatDays.WEEKENDS, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-13T07:00+02:00"))
    }

    @Test
    fun `the full mask resolves identically to EVERY_DAY`() {
        val after = instantAt(BERLIN, "2026-06-10T08:00")

        val fromMask = nextFor(7, 0, RepeatDays.fromMask(RepeatDays.ALL_MASK), after)

        assertThat(fromMask).isEqualTo(nextFor(7, 0, RepeatDays.EVERY_DAY, after))
    }

    // --- T12–T13: every repeat configuration ---

    @Test
    fun `all 128 repeat masks yield increasing, in-mask occurrences at the alarm's local time`() {
        val time = TimeOfDay(2, 30) // deliberately inside Berlin's spring-forward gap one night
        val after = instantAt(BERLIN, "2026-03-01T12:00")

        for (mask in 0..RepeatDays.ALL_MASK) {
            val repeatDays = RepeatDays.fromMask(mask)
            val occurrences =
                AlarmOccurrences.sequence(time, repeatDays, after, BERLIN).take(10).toList()

            val locals = occurrences.map { it.localAt(BERLIN) }
            if (mask == 0) {
                assertThat(locals.map { it.toLocalDate() })
                    .isEqualTo(generateSequence(locals.first().toLocalDate()) { it.plusDays(1) }.take(10).toList())
            } else {
                assertThat(locals.map { it.dayOfWeek }.filterNot { it in repeatDays }).isEmpty()
            }
            assertThat(occurrences).isInStrictOrder()
            assertThat(occurrences.filter { it <= after }).isEmpty()
            assertThat(
                locals.filterNot {
                    it.toLocalTime() == LocalTime.of(2, 30) ||
                        hasGapAt(BERLIN, LocalDateTime.of(it.toLocalDate(), LocalTime.of(2, 30)))
                },
            ).isEmpty()
        }
    }

    @Test
    fun `a long take is strictly increasing with no duplicates`() {
        val after = instantAt(BERLIN, "2026-01-01T00:00")

        val occurrences = take(30, hour = 2, minute = 30, repeatDays = RepeatDays.EVERY_DAY, after = after)

        assertThat(occurrences).isInStrictOrder()
    }

    // --- T14–T25: DST ---

    @Test
    fun `a Berlin 0230 alarm on a spring-forward night rings at 0330 rather than vanishing`() {
        val after = instantAt(BERLIN, "2026-03-28T12:00")

        val next = nextFor(hour = 2, minute = 30, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-03-29T03:30+02:00"))
    }

    @Test
    fun `a Berlin 0130 alarm is untouched by the spring-forward gap`() {
        val after = instantAt(BERLIN, "2026-03-28T12:00")

        val next = nextFor(hour = 1, minute = 30, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-03-29T01:30+01:00"))
    }

    @Test
    fun `0230 and 0330 collapse onto the same moment on a spring-forward night`() {
        val after = instantAt(BERLIN, "2026-03-28T12:00")

        val halfPastThree = nextFor(hour = 3, minute = 30, after = after)

        assertThat(halfPastThree).isEqualTo(offsetInstant("2026-03-29T03:30+02:00"))
        assertThat(halfPastThree).isEqualTo(nextFor(hour = 2, minute = 30, after = after))
    }

    @Test
    fun `a Berlin 0230 alarm on a fall-back night takes the earlier of the two 0230s`() {
        val after = instantAt(BERLIN, "2026-10-24T12:00")

        val next = nextFor(hour = 2, minute = 30, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-10-25T02:30+02:00"))
    }

    @Test
    fun `the fall-back 0230 is emitted exactly once`() {
        val after = instantAt(BERLIN, "2026-10-24T12:00")

        val occurrences = take(2, hour = 2, minute = 30, after = after)

        assertThat(occurrences).containsExactly(
            offsetInstant("2026-10-25T02:30+02:00"),
            offsetInstant("2026-10-26T02:30+01:00"),
        ).inOrder()
    }

    @Test
    fun `wall time is preserved across a transition even though the instant interval is not`() {
        val spring = take(2, hour = 12, minute = 0, after = instantAt(BERLIN, "2026-03-28T11:00"))
        val fall = take(2, hour = 12, minute = 0, after = instantAt(BERLIN, "2026-10-24T11:00"))

        assertThat(spring[1] - spring[0]).isEqualTo(23.hours)
        assertThat(fall[1] - fall[0]).isEqualTo(25.hours)
    }

    @Test
    fun `a New York 0230 alarm on a spring-forward night resolves to 0330 minus four`() {
        val after = instantAt(NEW_YORK, "2026-03-07T12:00")

        val next = nextFor(hour = 2, minute = 30, after = after, zone = NEW_YORK)

        assertThat(next).isEqualTo(offsetInstant("2026-03-08T03:30-04:00"))
    }

    @Test
    fun `a New York 0130 alarm on a fall-back night takes the earlier offset`() {
        val after = instantAt(NEW_YORK, "2026-10-31T12:00")

        val occurrences = take(2, hour = 1, minute = 30, after = after, zone = NEW_YORK)

        assertThat(occurrences).containsExactly(
            offsetInstant("2026-11-01T01:30-04:00"),
            offsetInstant("2026-11-02T01:30-05:00"),
        ).inOrder()
    }

    @Test
    fun `a thirty-minute gap shifts the alarm by thirty minutes, not by an hour`() {
        val after = instantAt(LORD_HOWE, "2026-10-03T12:00")

        val next = nextFor(hour = 2, minute = 15, after = after, zone = LORD_HOWE)

        assertThat(next).isEqualTo(offsetInstant("2026-10-04T02:45+11:00"))
        assertThat(next!!.localAt(LORD_HOWE)).isEqualTo(LocalDateTime.parse("2026-10-04T02:45"))
    }

    @Test
    fun `a skipped calendar day collapses onto the next day without emitting it twice`() {
        val after = offsetInstant("2011-12-29T20:00-10:00")

        val occurrences = take(2, hour = 7, minute = 0, after = after, zone = APIA)

        assertThat(occurrences).containsExactly(
            offsetInstant("2011-12-31T07:00+14:00"),
            offsetInstant("2012-01-01T07:00+14:00"),
        ).inOrder()
    }

    @Test
    fun `in UTC every interval is exactly twenty-four hours`() {
        val after = instantAt(UTC_ZONE, "2026-01-01T00:00")

        val occurrences = take(400, hour = 7, minute = 0, after = after, zone = UTC_ZONE)

        assertThat(occurrences.zipWithNext { a, b -> b - a }.distinct()).containsExactly(24.hours)
    }

    @Test
    fun `the same alarm re-resolved in another zone is another moment`() {
        val after = instantAt(UTC_ZONE, "2026-06-10T00:00")

        val berlin = nextFor(hour = 7, minute = 0, after = after, zone = BERLIN)!!
        val newYork = nextFor(hour = 7, minute = 0, after = after, zone = NEW_YORK)!!

        val offsetDifference =
            (newYork.offsetAt(NEW_YORK).totalSeconds - berlin.offsetAt(BERLIN).totalSeconds).toLong()
        assertThat((newYork - berlin).inWholeSeconds).isEqualTo(-offsetDifference)
    }

    // --- T26–T31: boundaries ---

    @Test
    fun `the scan terminates within a week for a single-day mask`() {
        val epoch = Instant.fromEpochMilliseconds(0L)

        val next = nextFor(
            hour = 7,
            minute = 0,
            repeatDays = RepeatDays.of(DayOfWeek.MONDAY),
            after = epoch,
            zone = UTC_ZONE,
        )

        assertThat(next!! - epoch).isLessThan(24.hours * 8)
    }

    @Test
    fun `no emitted occurrence is at or before after`() {
        val after = instantAt(BERLIN, "2026-03-15T13:37")

        val occurrences = take(50, hour = 13, minute = 37, repeatDays = RepeatDays.EVERY_DAY, after = after)

        assertThat(occurrences.filter { it <= after }).isEmpty()
    }

    @Test
    fun `a midnight alarm asked a millisecond before midnight fires at the coming midnight`() {
        val after = offsetInstant("2026-06-11T00:00+02:00") - 1.milliseconds

        val next = nextFor(hour = 0, minute = 0, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-11T00:00+02:00"))
    }

    @Test
    fun `a 2359 alarm asked exactly at 2359 waits for tomorrow`() {
        val after = offsetInstant("2026-06-10T23:59+02:00")

        val next = nextFor(hour = 23, minute = 59, after = after)

        assertThat(next).isEqualTo(offsetInstant("2026-06-11T23:59+02:00"))
    }

    @Test
    fun `the gap primitive maps 0230 and 0330 to the same instant`() {
        val springForward = LocalDate.parse("2026-03-29")

        val halfPastTwo = AlarmOccurrences.at(springForward, TimeOfDay(2, 30), BERLIN)

        assertThat(halfPastTwo).isEqualTo(AlarmOccurrences.at(springForward, TimeOfDay(3, 30), BERLIN))
    }

    @Test
    fun `iterating one sequence twice yields the same elements both times`() {
        val after = instantAt(BERLIN, "2026-03-28T12:00")
        val sequence = AlarmOccurrences.sequence(TimeOfDay(2, 30), RepeatDays.EVERY_DAY, after, BERLIN)

        val first = sequence.take(5).toList()

        assertThat(sequence.take(5).toList()).isEqualTo(first)
    }
}
