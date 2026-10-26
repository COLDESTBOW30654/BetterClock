package de.jeanlucmakiola.clockula.domain.bedtime

import de.jeanlucmakiola.clockula.domain.alarm.AlarmOccurrences
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/** One night of bedtime: on from [start] (inclusive) to [end] (exclusive). */
data class BedtimeWindow(val start: Instant, val end: Instant) {
    operator fun contains(instant: Instant): Boolean = instant >= start && instant < end
}

/**
 * Where a bedtime schedule stands at a given instant. Like the alarm path,
 * every window is re-resolved from local times and the zone, never by adding
 * a fixed length to the last one, so a DST night is as long as the clock
 * says it is.
 */
object BedtimeSchedule {

    /**
     * The window for the night of [date], if [date] is one of the schedule's
     * nights. A night is named by its evening, as people name it: a bedtime
     * in the small hours (before 06:00; 00:30, say) is *after* that evening,
     * so "Thursday night" at 00:30 starts on Friday's calendar date. A later
     * one (a day sleeper's 08:00) is on the day itself. It ends at the first wake time after it starts, so a wake time
     * before the bedtime means the next morning. An equal bedtime and wake
     * time is no window at all: read as a whole day, every night selected
     * would join into a Do Not Disturb that never ends.
     */
    fun windowOn(settings: BedtimeSettings, date: LocalDate, zone: ZoneId): BedtimeWindow? {
        if (date.dayOfWeek !in settings.days || settings.bedtime == settings.wakeTime) return null
        // Next morning or same day is decided on the local times, before DST
        // resolution: a bedtime in a spring-forward gap shifts later and must
        // not push a same-night wake time to the following day.
        val startDate = if (settings.bedtime.minutesOfDay < SMALL_HOURS_END) date.plusDays(1) else date
        val endDate =
            if (settings.wakeTime.minutesOfDay > settings.bedtime.minutesOfDay) startDate else startDate.plusDays(1)
        val start = AlarmOccurrences.at(startDate, settings.bedtime, zone)
        val end = AlarmOccurrences.at(endDate, settings.wakeTime, zone)
        return if (end > start) BedtimeWindow(start, end) else null
    }

    /** The window [now] falls in, or null when it is daytime or the schedule is off. */
    fun activeWindow(settings: BedtimeSettings, now: Instant, zone: ZoneId): BedtimeWindow? {
        if (!settings.enabled) return null
        val today = today(now, zone)
        // A window is at most a day long and starts on its night's date or
        // the day after, so one that contains now belongs to one of the last
        // three nights.
        return listOf(today, today.minusDays(1), today.minusDays(2))
            .firstNotNullOfOrNull { date -> windowOn(settings, date, zone)?.takeIf { now in it } }
    }

    /** The first window that starts strictly after [now], within the coming week. */
    fun nextWindow(settings: BedtimeSettings, now: Instant, zone: ZoneId): BedtimeWindow? {
        if (!settings.enabled) return null
        val today = today(now, zone)
        return (-1L..7L)
            .firstNotNullOfOrNull { offset ->
                windowOn(settings, today.plusDays(offset), zone)?.takeIf { it.start > now }
            }
    }

    /**
     * The upcoming window whose reminder is due at [now]: [now] lies between
     * its reminder time and its start. Null when reminders are off, or when
     * [now] is already inside a window (the reminder has nothing left to say).
     */
    fun dueReminder(settings: BedtimeSettings, now: Instant, zone: ZoneId): BedtimeWindow? {
        if (!settings.enabled || settings.reminderMinutes <= 0) return null
        if (activeWindow(settings, now, zone) != null) return null
        val next = nextWindow(settings, now, zone) ?: return null
        return next.takeIf { now >= reminderAt(settings, next) }
    }

    /**
     * When the schedule next needs attention: the end of the current window,
     * the next window's reminder or the next window's start, whichever comes
     * first. Null when there is nothing to schedule.
     */
    fun nextEvent(settings: BedtimeSettings, now: Instant, zone: ZoneId): Instant? {
        if (!settings.enabled) return null
        val active = activeWindow(settings, now, zone)
        val next = nextWindow(settings, now, zone)
        val reminder = next
            ?.takeIf { settings.reminderMinutes > 0 }
            ?.let { reminderAt(settings, it) }
            ?.takeIf { it > now }
        return listOfNotNull(active?.end, reminder, next?.start).minOrNull()
    }

    private fun reminderAt(settings: BedtimeSettings, window: BedtimeWindow): Instant =
        window.start - settings.reminderMinutes.minutes

    private const val SMALL_HOURS_END = 6 * 60

    private fun today(now: Instant, zone: ZoneId): LocalDate = now.toJavaInstant().atZone(zone).toLocalDate()
}
