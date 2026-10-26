package de.jeanlucmakiola.clockula.domain.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * Where the next whole second (or minute) of the wall clock falls. A readout
 * that shows whole units changes exactly at these instants, so waking there
 * rather than on a free-running cadence is what keeps it on time without
 * waking more often than it changes.
 */
object WallBoundaries {

    /**
     * How long from [now] until the next instant that is a whole multiple of
     * [unit] since the epoch. Always in `(0, unit]`: standing exactly on a
     * boundary waits for the *next* one, so a loop over this never spins.
     *
     * Every zone in use today is offset from UTC by whole minutes, so a
     * boundary of the epoch is a boundary of every zone's local second and
     * minute alike.
     */
    fun untilNext(now: Instant, unit: Duration): Duration {
        val unitMillis = unit.inWholeMilliseconds
        require(unitMillis > 0) { "unit must be at least a millisecond: $unit" }
        val into = Math.floorMod(now.toEpochMilliseconds(), unitMillis)
        return (unitMillis - into).milliseconds
    }
}
