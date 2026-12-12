package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.PauseRange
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
     * [notBefore] is a scheduled date: no candidate on an earlier local date.
     * It is a floor, not a filter, so the sequence stays infinite — a date that
     * has already gone by (the phone was off all day) leaves the alarm behaving
     * as the plain one-shot it would be without one. [pause] drops every
     * candidate whose local date falls inside it; it is jumped, not walked, so
     * a corrupt pause centuries long costs nothing.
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
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
    ): Sequence<Instant> = Sequence {
        iterator {
            // One day back, because a gap can push a candidate from the previous
            // local date past [after].
            var date = firstDateFor(after, zone).let { first ->
                if (notBefore != null && notBefore.isAfter(first)) notBefore else first
            }
            var previous: Instant? = null
            while (true) {
                if (pause != null && date in pause) {
                    date = pause.end.plusDays(1)
                    continue
                }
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
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
    ): Instant? = sequence(time, repeatDays, after, zone, notBefore, pause).firstOrNull()

    /**
     * The earliest local date [sequence] looks at for [after]. A scheduled date
     * or a pause ending before it can no longer change a single candidate, which
     * is what makes it safe to clear one there.
     */
    fun firstDateFor(after: Instant, zone: ZoneId): LocalDate = after.localDate(zone).minusDays(1)

    private fun Instant.localDate(zone: ZoneId): LocalDate =
        java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone).toLocalDate()
}
