package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The ramp is a pure function of elapsed time, so "it never starts at silence
 * and never overshoots" is an assertion rather than a listening test.
 */
class VolumeRampTest {

    private val ramp = 15.seconds

    @Test
    fun `the ramp starts at the floor rather than at silence`() {
        val level = VolumeRamp.levelAt(Duration.ZERO, ramp)

        assertThat(level).isEqualTo(AlarmRing.MIN_VOLUME)
    }

    @Test
    fun `the ramp reaches full volume exactly at its end`() {
        val level = VolumeRamp.levelAt(ramp, ramp)

        assertThat(level).isEqualTo(1f)
    }

    @Test
    fun `past the end the ramp stays at full volume`() {
        val level = VolumeRamp.levelAt(30.seconds, ramp)

        assertThat(level).isEqualTo(1f)
    }

    @Test
    fun `a zero ramp is full volume immediately`() {
        assertThat(VolumeRamp.levelAt(5.seconds, Duration.ZERO)).isEqualTo(1f)
        assertThat(VolumeRamp.levelAt(Duration.ZERO, Duration.ZERO)).isEqualTo(1f)
    }

    @Test
    fun `a negative elapsed reading never falls below the floor`() {
        val level = VolumeRamp.levelAt((-5).seconds, ramp)

        assertThat(level).isEqualTo(AlarmRing.MIN_VOLUME)
    }

    @Test
    fun `the ramp never gets quieter as it runs`() {
        val samples = (0..100).map { step -> VolumeRamp.levelAt((ramp / 100) * step, ramp) }

        assertThat(samples.zipWithNext().filter { (a, b) -> b < a }).isEmpty()
    }

    @Test
    fun `every sample across and beyond the ramp stays inside the floor and the ceiling`() {
        val samples = (0..100).map { step ->
            VolumeRamp.levelAt((-5).seconds + (35.seconds / 100) * step, ramp)
        }

        assertThat(samples.filterNot { it >= AlarmRing.MIN_VOLUME && it <= 1f }).isEmpty()
    }
}
