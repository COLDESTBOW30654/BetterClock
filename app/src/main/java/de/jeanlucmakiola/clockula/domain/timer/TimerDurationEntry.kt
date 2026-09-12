package de.jeanlucmakiola.clockula.domain.timer

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Digits as typed, right-aligned, at most six (HHMMSS). The keypad's whole state (D23). */
data class TimerDurationEntry(val digits: String = "") {

    val isEmpty: Boolean get() = digits.isEmpty()

    /**
     * "H:MM:SS" over the typed digits. Built by concatenating the typed
     * characters rather than formatted, so it is ASCII under a locale with its
     * own numerals without asking for `Locale.ROOT` at every call site.
     */
    val display: String
        get() {
            val padded = digits.padStart(DIGITS, '0')
            val hours = padded.substring(0, 2).trimStart('0').ifEmpty { "0" }
            return "$hours:${padded.substring(2, 4)}:${padded.substring(4, 6)}"
        }

    /**
     * h*3600 + m*60 + s — **minutes and seconds are not clamped to 59**, so
     * `0:00:99` is 99 seconds and `0:99:99` is 1:40:39. Google Clock's
     * forgiving behaviour (docs/PLAN.md §11 names it the interaction
     * reference). Zero when empty.
     */
    val duration: Duration
        get() {
            val padded = digits.padStart(DIGITS, '0')
            val hours = padded.substring(0, 2).toLong()
            val minutes = padded.substring(2, 4).toLong()
            val seconds = padded.substring(4, 6).toLong()
            return (hours * 3_600L + minutes * 60L + seconds).seconds
        }

    /** [duration] inside `TimerPresets.MIN..MAX`. */
    val canStart: Boolean get() = duration in TimerPresets.MIN..TimerPresets.MAX

    /** A non-digit, a seventh digit, and a leading zero into an empty entry are all ignored. */
    fun plusDigit(digit: Char): TimerDurationEntry = when {
        !digit.isDigit() -> this
        digits.length >= DIGITS -> this
        // A leading zero would consume one of the six places without changing
        // the readout, so the sixth digit typed would fall off the end.
        digits.isEmpty() && digit == '0' -> this
        else -> TimerDurationEntry(digits + digit)
    }

    fun backspace(): TimerDurationEntry =
        if (digits.isEmpty()) this else TimerDurationEntry(digits.dropLast(1))

    fun cleared(): TimerDurationEntry = TimerDurationEntry()

    private companion object {
        /** HHMMSS. */
        const val DIGITS = 6
    }
}
