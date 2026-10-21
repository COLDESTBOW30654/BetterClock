package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * The alarm ring cycle's constants. They are values rather than settings
 * (docs/PLAN.md §4). How long an alarm rings before it is silenced as missed
 * became a setting in #17: `ClockDefaults.alarmSilenceAfter`. The audio
 * chain's own constants live in `domain/ring/RingAudio`, shared with the
 * timer's ring.
 */
object AlarmRing {
    /**
     * How late a fire may arrive and still count. A fire delayed by doze, a slow
     * boot or a `TIME_SET` nudge still rings; one missed by hours does not.
     */
    val FIRE_GRACE: Duration = 2.minutes

    /**
     * The least time a late snooze is still kept: v1's fixed ring window. A
     * snooze delayed by a reboot or by Doze is kept for the "Silence after"
     * window or this, whichever is longer, so a short window never makes a
     * promised snooze easier to lose.
     */
    val SNOOZE_GRACE: Duration = SilenceAfter.DEFAULT_MINUTES.minutes

    /** How late a snooze may come due and still ring, given the ring window. */
    fun snoozeGrace(silenceAfter: Duration): Duration = maxOf(silenceAfter, SNOOZE_GRACE)
}
