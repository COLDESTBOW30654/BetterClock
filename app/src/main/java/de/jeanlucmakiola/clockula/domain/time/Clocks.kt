package de.jeanlucmakiola.clockula.domain.time

import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Wall-clock time: what the user's calendar says. Moves when the user or the
 * network changes the system time, and across DST. Alarms and record
 * timestamps use this — never a running timer.
 */
interface WallClock {
    fun now(): Instant
}

/**
 * Monotonic milliseconds since boot (`SystemClock.elapsedRealtime()`), as a
 * Duration. Never decreases within one boot and is immune to system-clock
 * changes; resets to zero on reboot. Running timers and the stopwatch use this.
 */
interface ElapsedRealtimeClock {
    fun elapsedRealtime(): Duration
}

/**
 * The device's current zone. Injected, never `ZoneId.systemDefault()` at a call
 * site, so a zone change is a value a test can hand over.
 */
interface ZoneProvider {
    fun current(): java.time.ZoneId

    /** Every zone id the device's tzdata knows. Injected for the same reason [current] is. */
    fun available(): Set<String>
}

/**
 * Emits on a fixed cadence so a readout can advance without a repository write.
 * Injected, never a raw `delay` at a call site, so a test drives the tick
 * instead of waiting for it. Emits once immediately, then every [period].
 */
interface Ticker {
    fun ticks(period: Duration): Flow<Unit>

    /**
     * Emits once immediately, then just after every wall-clock instant that is
     * a whole multiple of [unit] ([WallBoundaries.untilNext]). For a readout of
     * whole seconds or minutes: it wakes exactly when the readout changes and
     * not otherwise, so it is both on time and as rare as it can be.
     */
    fun alignedTicks(unit: Duration): Flow<Unit>
}

/**
 * The device's clock being changed under a running readout: the time set by
 * hand or by the network, the zone, or the 12/24-hour choice, which the
 * platform announces as a time change too. Emits once per change while
 * collected. Injected, so a test hands the change over instead of making one.
 */
interface ClockChanges {
    fun changes(): Flow<Unit>
}

/** The device's 12/24-hour choice, read afresh on every call. */
interface HourFormat {
    fun is24Hour(): Boolean
}
