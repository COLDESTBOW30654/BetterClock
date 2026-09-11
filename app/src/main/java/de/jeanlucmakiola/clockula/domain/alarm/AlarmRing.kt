package de.jeanlucmakiola.clockula.domain.alarm

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * The ring cycle's constants. They are values rather than settings: v1 does not
 * offer them to the user (docs/PLAN.md §4, slice plan D8/D19).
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

    /** How often the ringing service steps the volume ramp. */
    val RAMP_TICK: Duration = 200.milliseconds

    /** The ramp's floor — an alarm never starts at true silence. */
    const val MIN_VOLUME: Float = 0.05f
}
