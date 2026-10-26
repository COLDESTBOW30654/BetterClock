package de.jeanlucmakiola.clockula.domain.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * How long a minute-resolution readout may sleep: until the next wall-clock
 * minute begins, so it changes on the minute rather than up to a minute late,
 * and wakes once a minute rather than on a fixed sub-second cadence.
 */
object MinuteBoundary {

    private const val MILLIS_PER_MINUTE = 60_000L

    /**
     * From [now] to the start of the next minute, in `(0, 1 min]`: exactly on a
     * boundary is a whole minute away, never zero, so a caller looping on it
     * cannot spin.
     */
    fun untilNext(now: Instant): Duration {
        val intoMinute = Math.floorMod(now.toEpochMilliseconds(), MILLIS_PER_MINUTE)
        return (MILLIS_PER_MINUTE - intoMinute).milliseconds
    }
}
