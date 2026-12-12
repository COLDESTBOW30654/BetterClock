package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** One alarm about to ring, offered for dismissal before it does (#16). */
data class UpcomingNotice(
    val alarm: Alarm,
    /** The occurrence the notice is about; a dismissal names it, so a stale tap cannot reach a later one. */
    val fireAt: Instant,
)

/**
 * What the upcoming-alarm surface should show now, and when it next has to
 * look again. [nextCheckAt] is null when there is nothing left to look at.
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

    /**
     * Notices ordered by when they ring, then id. The next check is the
     * earliest of three instants still to come:
     *
     * - a window opening, so its notice goes up;
     * - a noticed occurrence's fire grace running out, so a notice whose fire
     *   came late (Doze, no exact alarms) does not outlive its alarm;
     * - an armed skip's ([pendingSkips]) fire grace running out, so a skip
     *   dismissed in advance is spent on time and the list stops saying
     *   "skipping next" about an occurrence that has gone by.
     *
     * Both of the last two wait out the grace rather than land on the
     * occurrence itself: a fire for it still in flight is refused as too late
     * by then, so the check can never race it.
     */
    fun plan(
        upcoming: List<UpcomingAlarm>,
        now: Instant,
        pendingSkips: List<Instant> = emptyList(),
        lead: Duration = LEAD,
        fireGrace: Duration = AlarmRing.FIRE_GRACE,
    ): UpcomingNoticePlan {
        val notices = upcoming
            .filter { isInWindow(it.nextFire, it.source, now, lead) }
            .map { UpcomingNotice(it.alarm, it.nextFire!!) }
            .sortedWith(compareBy({ it.fireAt }, { it.alarm.id }))
        val openings = upcoming
            .filter { it.source == FireSource.OCCURRENCE }
            .mapNotNull { entry -> entry.nextFire?.let { it - lead } }
        // Strictly past the grace: `onFire` still accepts a fire at exactly it.
        val afterGrace = fireGrace + 1.seconds
        val closings = notices.map { it.fireAt + afterGrace }
        val skipsSpent = pendingSkips.map { it + afterGrace }
        val nextCheckAt = (openings + closings + skipsSpent).filter { it > now }.minOrNull()
        return UpcomingNoticePlan(notices, nextCheckAt)
    }
}
