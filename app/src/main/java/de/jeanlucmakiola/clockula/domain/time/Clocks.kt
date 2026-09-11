package de.jeanlucmakiola.clockula.domain.time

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
}
