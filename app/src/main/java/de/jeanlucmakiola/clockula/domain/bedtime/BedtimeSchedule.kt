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
     * The window that starts on [date], if [date] is one of the schedule's
     * nights. It ends at the first wake time after it starts, so a wake time
     * before the bedtime means the next morning. An equal bedtime and wake
     * time is no window at all: read as a whole day, every night selected
     * would join into a Do Not Disturb that never ends.
     */
    fun windowOn(settings: BedtimeSettings, date: LocalDate, zone: ZoneId): BedtimeWindow? {
        if (date.dayOfWeek !in settings.days || settings.bedtime == settings.wakeTime) return null
        // Next morning or same day is decided on the local times, before DST
        // resolution: a bedtime in a spring-forward gap shifts later and must
        // not push a same-night wake time to the following day.
        val endDate = if (settings.wakeTime.minutesOfDay > settings.bedtime.minutesOfDay) date else date.plusDays(1)
        val start = AlarmOccurrences.at(date, settings.bedtime, zone)
        val end = AlarmOccurrences.at(endDate, settings.wakeTime, zone)
        return if (end > start) BedtimeWindow(start, end) else null
    }

    /** The window [now] falls in, or null when it is daytime or the schedule is off. */
    fun activeWindow(settings: BedtimeSettings, now: Instant, zone: ZoneId): BedtimeWindow? {
        if (!settings.enabled) return null
        val today = today(now, zone)
        // A window is at most a day long, so one that contains now started
        // today or the day before.
        return listOf(today, today.minusDays(1))
            .firstNotNullOfOrNull { date -> windowOn(settings, date, zone)?.takeIf { now in it } }
    }

    /** The first window that starts strictly after [now], within the coming week. */
    fun nextWindow(settings: BedtimeSettings, now: Instant, zone: ZoneId): BedtimeWindow? {
        if (!settings.enabled) return null
        val today = today(now, zone)
        return (0L..7L)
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

    private fun today(now: Instant, zone: ZoneId): LocalDate = now.toJavaInstant().atZone(zone).toLocalDate()
}
