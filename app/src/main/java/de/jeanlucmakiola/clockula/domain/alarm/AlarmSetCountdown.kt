package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.format.NextFireFormat
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import kotlin.time.Instant

/**
 * What "Alarm set for 7 hours and 12 minutes from now" says once the user has
 * set an alarm, or null when it should say nothing (#19).
 *
 * Only a natural occurrence is announced. A switched-off alarm will not ring at
 * all; a ringing or snoozed one is answering the snooze, not the change the
 * user just made, and "set for 9 minutes from now" would read as a mistake.
 */
object AlarmSetCountdown {
    /** Pure. The rounding is [NextFireFormat]'s, so the snackbar and the row agree. */
    fun of(upcoming: UpcomingAlarm?, now: Instant): NextFireLabel? {
        // A switched-off alarm resolves to FireSource.NONE, so this one check
        // also covers it.
        if (upcoming?.source != FireSource.OCCURRENCE) return null
        val nextFire = upcoming.nextFire ?: return null
        return NextFireFormat.labelFor(nextFire, now)
    }
}
