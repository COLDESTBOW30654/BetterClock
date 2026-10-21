package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** One alarm about to ring, offered for dismissal before it does (#16). */
data class UpcomingNotice(
    val alarm: Alarm,
    /** The occurrence the notice is about; a dismissal names it, so a stale tap cannot reach a later one. */
    val fireAt: Instant,
)

/**
 * What the upcoming-alarm surface should show now, and when it next has to
 * look again. [nextCheckAt] is null when no alarm's window is still to open.
 */
data class UpcomingNoticePlan(
    val notices: List<UpcomingNotice>,
    val nextCheckAt: Instant?,
)

/**
 * The "upcoming alarm" window: the stretch before an alarm rings in which it
 * can be dismissed without opening the app (#16). Pure; the engine and the
 * alarm list both ask it, so the notification and the row's chip agree.
 */
object UpcomingNotices {
    /**
     * How long before the ring the notice appears. AOSP DeskClock posts its
     * "Upcoming alarm" notification two hours ahead, which is also what Google
     * Clock is reported to do. Long enough to cover waking early; the notice
     * is silent, so being early costs nothing. A value, not a setting: the
     * notification channel is the off switch.
     */
    val LEAD: Duration = 2.hours

    /**
     * Only a natural occurrence still to come. A snoozed alarm already has its
     * own notification with a Dismiss, and a ringing one is the ring screen's,
     * where the dismiss challenge is.
     */
    fun isInWindow(nextFire: Instant?, source: FireSource, now: Instant, lead: Duration = LEAD): Boolean =
        source == FireSource.OCCURRENCE && nextFire != null && nextFire > now && nextFire - now <= lead

    /** Notices ordered by when they ring, then id; the next check is the earliest window still to open. */
    fun plan(upcoming: List<UpcomingAlarm>, now: Instant, lead: Duration = LEAD): UpcomingNoticePlan {
        val notices = upcoming
            .filter { isInWindow(it.nextFire, it.source, now, lead) }
            .map { UpcomingNotice(it.alarm, it.nextFire!!) }
            .sortedWith(compareBy({ it.fireAt }, { it.alarm.id }))
        val nextCheckAt = upcoming
            .filter { it.source == FireSource.OCCURRENCE }
            .mapNotNull { entry -> entry.nextFire?.let { it - lead } }
            .filter { it > now }
            .minOrNull()
        return UpcomingNoticePlan(notices, nextCheckAt)
    }
}
