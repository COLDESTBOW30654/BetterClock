package de.jeanlucmakiola.clockula.domain.stopwatch

import de.jeanlucmakiola.clockula.domain.Lap

enum class LapEmphasis { NONE, BEST, WORST }

data class LapStats(val bestIndex: Int?, val worstIndex: Int?) {

    fun emphasisFor(lapIndex: Int): LapEmphasis = when (lapIndex) {
        bestIndex -> LapEmphasis.BEST
        worstIndex -> LapEmphasis.WORST
        else -> LapEmphasis.NONE
    }

    companion object {
        /** Below three recorded laps there is no best and no worst (D7). */
        const val MIN_LAPS: Int = 3

        /** Pure; order-independent; ties go to the lowest index; all-equal gives neither. */
        fun of(laps: List<Lap>): LapStats {
            // With one lap there is nothing to compare; with two, "best" and
            // "worst" mark every row and say the same thing twice.
            if (laps.size < MIN_LAPS) return LapStats(bestIndex = null, worstIndex = null)

            val fastest = laps.minOf { it.split }
            val slowest = laps.maxOf { it.split }
            // Every lap identical is not a run with a best and a worst in it.
            if (fastest == slowest) return LapStats(bestIndex = null, worstIndex = null)

            // Ties go to the earliest lap: "first to achieve it" is the
            // defensible reading, and it is deterministic.
            return LapStats(
                bestIndex = laps.filter { it.split == fastest }.minOf { it.index },
                worstIndex = laps.filter { it.split == slowest }.minOf { it.index },
            )
        }
    }
}
