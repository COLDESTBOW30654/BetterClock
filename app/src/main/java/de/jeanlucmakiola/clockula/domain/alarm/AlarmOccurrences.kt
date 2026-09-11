package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Instant

/**
 * Local-date iteration into absolute instants. The one place in the app that
 * knows a DST gap or overlap exists: a next fire time is re-resolved from the
 * local time-of-day and the zone, never derived by adding millis to the last one
 * (docs/PLAN.md §4).
 */
object AlarmOccurrences {

    /**
     * `ZonedDateTime.of(date, time, zone).toInstant()`, with java.time's default
     * resolver and no help from us: a gap shifts forward by the gap's own length
     * (a 02:30 alarm on a spring-forward night rings at 03:30) and an overlap
     * takes the earlier offset (a fall-back 02:30 rings once, not twice).
     */
    fun at(date: LocalDate, time: TimeOfDay, zone: ZoneId): Instant =
        ZonedDateTime.of(date, LocalTime.of(time.hour, time.minute), zone)
            .toInstant()
            .let { Instant.fromEpochMilliseconds(it.toEpochMilli()) }

    /**
     * Strictly increasing instants, each strictly after [after]. Infinite for any
     * mask, including [RepeatDays.NONE], which matches every day — a one-shot
     * alarm is just "the next daily candidate", and what makes it one-shot is
     * what happens after it rings.
     *
     * Two local dates can collapse onto one instant (a skipped calendar day, a
     * gap), so a candidate that did not advance is dropped and the caller may
     * rely on `drop(1)` meaning "the one after".
     */
    fun sequence(
        time: TimeOfDay,
        repeatDays: RepeatDays,
        after: Instant,
        zone: ZoneId,
    ): Sequence<Instant> = Sequence {
        iterator {
            // One day back, because a gap can push a candidate from the previous
            // local date past [after].
            var date = after.localDate(zone).minusDays(1)
            var previous: Instant? = null
            while (true) {
                if (!repeatDays.isRepeating || date.dayOfWeek in repeatDays) {
                    val candidate = at(date, time, zone)
                    val last = previous
                    if (candidate > after && (last == null || candidate > last)) {
                        previous = candidate
                        yield(candidate)
                    }
                }
                date = date.plusDays(1)
            }
        }
    }

    fun next(
        time: TimeOfDay,
        repeatDays: RepeatDays,
        after: Instant,
        zone: ZoneId,
    ): Instant? = sequence(time, repeatDays, after, zone).firstOrNull()

    private fun Instant.localDate(zone: ZoneId): LocalDate =
        java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone).toLocalDate()
}
