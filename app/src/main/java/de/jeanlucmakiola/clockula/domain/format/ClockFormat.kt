package de.jeanlucmakiola.clockula.domain.format

import java.util.Locale
import kotlin.math.ceil
import kotlin.time.Duration

/**
 * The one place a duration becomes a readout: `M:SS` under an hour, `H:MM:SS`
 * at or above it, ASCII digits through `Locale.ROOT` so the glyph columns do
 * not jitter as the numbers change.
 */
object ClockFormat {

    /** Counts *down*: rounds up to the next whole second. Negative reads as zero. */
    fun countdown(remaining: Duration): String {
        if (remaining <= Duration.ZERO) return format(0L)
        // Rounded up, so a timer with a millisecond left reads 0:01 and only
        // reads 0:00 when it is genuinely done.
        return format(ceil(remaining.inWholeMilliseconds / 1000.0).toLong())
    }

    /** Counts *up*: truncates to whole seconds. Negative reads as zero. */
    fun elapsed(elapsed: Duration): String {
        if (elapsed <= Duration.ZERO) return format(0L)
        // Truncated, so a stopwatch readout never runs ahead of reality.
        return format(elapsed.inWholeSeconds)
    }

    private fun format(totalSeconds: Long): String {
        val hours = totalSeconds / 3_600
        val minutes = (totalSeconds % 3_600) / 60
        val seconds = totalSeconds % 60
        // Locale.ROOT, not the default: the readout is a column of glyphs, and
        // a locale with its own numerals would change their width mid-count.
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }
}
