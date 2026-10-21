package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant

/**
 * What an alarm's scheduled date and pause mean *right now*, for the surfaces
 * that describe an alarm. The resolver decides when it rings; this only keeps
 * the words beside it honest. A stored date or pause outlives its usefulness
 * by up to a day before the resolver clears it, and in that window it must not
 * be shown as though it still applied.
 */
object AlarmSchedule {

    /**
     * The local date [now] falls on in [zone].
     */
    fun today(now: Instant, zone: ZoneId): LocalDate =
        java.time.Instant.ofEpochMilli(now.toEpochMilliseconds()).atZone(zone).toLocalDate()

    /**
     * A one-shot alarm's scheduled date while its occurrence is still ahead.
     * Null once it has gone by: the alarm then rings like a plain one-shot,
     * and saying "Scheduled for" a day in the past would be a lie.
     */
    fun upcomingDate(alarm: Alarm, now: Instant, zone: ZoneId): LocalDate? {
        if (alarm.repeatDays.isRepeating) return null
        val date = alarm.scheduledDate ?: return null
        return date.takeIf { isAhead(it, alarm.time, now, zone) }
    }

    /** Whether [time] on [date] is still to come — the one test a scheduled date must pass. */
    fun isAhead(date: LocalDate, time: TimeOfDay, now: Instant, zone: ZoneId): Boolean =
        AlarmOccurrences.at(date, time, zone) > now

    /** A repeating alarm's pause while any day of it is still to come — today included. */
    fun currentPause(alarm: Alarm, now: Instant, zone: ZoneId): PauseRange? {
        if (!alarm.repeatDays.isRepeating) return null
        val pause = alarm.pause ?: return null
        return pause.takeUnless { it.end.isBefore(today(now, zone)) }
    }

    /**
     * The first date a one-shot alarm at [time] can be scheduled on: the date
     * of its next occurrence. Today while today's [time] is still ahead,
     * tomorrow once it has gone by — so the picker cannot offer a date whose
     * alarm would already be in the past.
     */
    fun earliestDate(time: TimeOfDay, now: Instant, zone: ZoneId): LocalDate {
        // Every day matches RepeatDays.NONE, so the sequence is never empty.
        val next = AlarmOccurrences.next(time, RepeatDays.NONE, now, zone) ?: now
        return today(next, zone)
    }
}
