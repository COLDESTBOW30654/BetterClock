package de.jeanlucmakiola.clockula.domain.format

import java.util.Locale
import kotlin.time.Duration

/** The big readout, split so the hundredths can be drawn smaller than the seconds (D5). */
data class StopwatchReadout(
    /** `M:SS` under an hour, `H:MM:SS` at or above it — exactly `ClockFormat.elapsed`. */
    val major: String,
    /** Exactly two ASCII digits, `00`..`99`. Truncated, never rounded. */
    val hundredths: String,
) {
    /** `"$major.$hundredths"`. */
    val text: String get() = "$major.$hundredths"
}

object StopwatchFormat {

    fun readout(elapsed: Duration): StopwatchReadout {
        // The whole-second half is ClockFormat's, called and not reimplemented,
        // so the tab, the pill and the timer row can never disagree about what
        // a duration reads — and its truncate-never-round rule is inherited.
        if (elapsed <= Duration.ZERO) return StopwatchReadout(ClockFormat.elapsed(Duration.ZERO), "00")

        val hundredths = (elapsed.inWholeMilliseconds % 1_000L) / 10L
        return StopwatchReadout(
            major = ClockFormat.elapsed(elapsed),
            // Locale.ROOT for ClockFormat's own reason: a locale with its own
            // numerals would change the glyph width mid-count.
            hundredths = String.format(Locale.ROOT, "%02d", hundredths),
        )
    }

    /** [readout] as one string; the lap table's and the paused notification's form. */
    fun precise(elapsed: Duration): String = readout(elapsed).text
}
