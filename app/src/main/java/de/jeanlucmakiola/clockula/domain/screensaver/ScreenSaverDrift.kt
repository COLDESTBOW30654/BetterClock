package de.jeanlucmakiola.clockula.domain.screensaver

import kotlin.time.Instant

/**
 * Where the screen saver's clock sits, so a face left up all night never
 * burns into an OLED panel: it moves to a new spot once a minute, as AOSP's
 * DeskClock screen saver does.
 *
 * A position is a pair of fractions of the *free* space — the screen minus
 * the clock itself — so `0f` is flush with the left/top edge and `1f` with
 * the right/bottom one, at any screen and clock size. Derived from the minute
 * alone rather than from a random source, so the clock lands on the same spot
 * however often the minute is re-read (a recomposition, a time change) and
 * moves only when the minute does.
 */
object ScreenSaverDrift {

    data class Position(val x: Float, val y: Float)

    /** The spot for the minute [now] falls in. Both fractions in `[0, 1]`. */
    fun positionAt(now: Instant): Position {
        val minute = Math.floorDiv(now.epochSeconds, SECONDS_PER_MINUTE)
        val bits = mix(minute)
        return Position(x = fraction(bits ushr 40), y = fraction(bits ushr 16))
    }

    /** The low 24 bits of [bits] as a fraction in `[0, 1]`. */
    private fun fraction(bits: Long): Float = (bits and MASK_24).toFloat() / MASK_24

    /**
     * SplitMix64's finaliser: consecutive minutes land on unrelated spots,
     * where a plain modulo would walk the clock across the screen in a line.
     */
    private fun mix(seed: Long): Long {
        var z = seed + GOLDEN_GAMMA
        z = (z xor (z ushr 30)) * MIX_1
        z = (z xor (z ushr 27)) * MIX_2
        return z xor (z ushr 31)
    }

    private const val SECONDS_PER_MINUTE = 60L
    private const val MASK_24 = 0xFFFFFFL
    private const val GOLDEN_GAMMA = -0x61c8864680b583ebL
    private const val MIX_1 = -0x40a7b892e31b1a47L
    private const val MIX_2 = -0x6b2fb644ecceee15L
}
