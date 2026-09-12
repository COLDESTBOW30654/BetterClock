package de.jeanlucmakiola.clockula.domain.timer

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The app-wide quick-start durations: sanitised both ways, stored as one string (D13). */
object TimerPresets {
    /** 1, 2, 3, 5, 10, 15, 30 min, 1 h. */
    val BUILT_IN: List<Duration> =
        listOf(1.minutes, 2.minutes, 3.minutes, 5.minutes, 10.minutes, 15.minutes, 30.minutes, 1.hours)

    /** `ClockPrefs`' own clamp, so nothing the user can choose is clamped away on the next read. */
    val MIN: Duration = 1.seconds

    val MAX: Duration = 24.hours

    const val LIMIT: Int = 12

    /**
     * Out-of-range entries **dropped** (never clamped), de-duplicated,
     * ascending, capped. A clamp would silently turn one preset into another,
     * possibly a duplicate.
     */
    fun sanitise(values: List<Duration>): List<Duration> = values
        .filter { it in MIN..MAX }
        .distinct()
        .sorted()
        .take(LIMIT)

    fun plus(current: List<Duration>, value: Duration): List<Duration> = sanitise(current + value)

    fun minus(current: List<Duration>, value: Duration): List<Duration> = sanitise(current - value)

    /** Millis joined by ','. */
    fun encode(values: List<Duration>): String =
        values.joinToString(SEPARATOR) { it.inWholeMilliseconds.toString() }

    /** Never throws; a malformed or empty string is an empty list. */
    fun decode(raw: String): List<Duration> = raw
        .split(SEPARATOR)
        .mapNotNull { it.trim().toLongOrNull()?.milliseconds }

    private const val SEPARATOR = ","
}
