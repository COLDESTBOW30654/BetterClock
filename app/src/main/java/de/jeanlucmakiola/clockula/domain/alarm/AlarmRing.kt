package de.jeanlucmakiola.clockula.domain.alarm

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
}
