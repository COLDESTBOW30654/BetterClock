package de.jeanlucmakiola.clockula.domain

import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.time.Instant
import kotlin.time.toJavaInstant

object AlarmDefaults {
    /** The next whole hour in [zone], as a local time of day. Never "now". */
    fun nextWholeHour(now: Instant, zone: ZoneId): TimeOfDay {
        // An hour of *real* time, then truncated in the zone: on a spring-forward
        // night 01:30 + 1h is 03:30 local, which truncates to the 03:00 that
        // actually arrives. Adding an hour to the local reading would have
        // offered 02:00, an hour that does not happen that night.
        val local = now.toJavaInstant()
            .atZone(zone)
            .plusHours(1)
            .truncatedTo(ChronoUnit.HOURS)
        return TimeOfDay(local.hour, local.minute)
    }
}
