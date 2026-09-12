package de.jeanlucmakiola.clockula.domain.alarm

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * The alarm ring cycle's constants. They are values rather than settings: v1
 * does not offer them to the user (docs/PLAN.md §4). The audio chain's own
 * constants live in `domain/ring/RingAudio`, shared with the timer's ring.
 */
object AlarmRing {
    /**
     * How long an undismissed alarm rings before it is silenced as missed.
     * AOSP DeskClock's default, and the window a resumed ring is measured against.
     */
    val AUTO_SILENCE_AFTER: Duration = 10.minutes

    /**
     * How late a fire may arrive and still count. A fire delayed by doze, a slow
     * boot or a `TIME_SET` nudge still rings; one missed by hours does not.
     */
    val FIRE_GRACE: Duration = 2.minutes
}
