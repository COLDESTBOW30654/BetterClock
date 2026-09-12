package de.jeanlucmakiola.clockula.domain.ring

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The looped waveform, now shared by both ring paths (slice plan D8). Moved
 * here with its assertion unchanged: the pattern did not change, only where it
 * lives.
 */
class VibrationPatternTest {

    @Test
    fun `the vibration pattern is a loopable, non-empty pair of timings and amplitudes`() {
        val timings = VibrationPattern.TIMINGS
        val amplitudes = VibrationPattern.AMPLITUDES

        assertThat(timings.size).isEqualTo(amplitudes.size)
        assertThat(timings.size).isGreaterThan(0)
        assertThat(VibrationPattern.REPEAT_INDEX).isIn(timings.indices.toList())
        assertThat(timings.filter { it <= 0L }).isEmpty()
        assertThat(amplitudes.filterNot { it in 0..255 }).isEmpty()
        assertThat(amplitudes.filter { it > 0 }).isNotEmpty()
    }
}
