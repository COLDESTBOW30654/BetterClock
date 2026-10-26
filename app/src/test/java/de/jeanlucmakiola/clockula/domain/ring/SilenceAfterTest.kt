package de.jeanlucmakiola.clockula.domain.ring

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** #17: what a stored "Silence after" value means to the two engines. */
class SilenceAfterTest {

    @Test
    fun `the default is v1's fixed ten minutes, for alarms and timers alike`() {
        val defaults = ClockDefaults()

        assertThat(defaults.alarmSilenceAfter).isEqualTo(10.minutes)
        assertThat(defaults.timerSilenceAfter).isEqualTo(10.minutes)
    }

    @Test
    fun `a stored value is that many minutes`() {
        assertThat(SilenceAfter.window(1)).isEqualTo(1.minutes)
        assertThat(SilenceAfter.window(25)).isEqualTo(25.minutes)
    }

    @Test
    fun `Never is the hard stop, an hour`() {
        assertThat(SilenceAfter.window(SilenceAfter.NEVER)).isEqualTo(SilenceAfter.HARD_STOP)
        assertThat(SilenceAfter.HARD_STOP).isEqualTo(1.hours)
        assertThat(SilenceAfter.WAKE_LOCK_TIMEOUT).isGreaterThan(SilenceAfter.HARD_STOP)
    }

    @Test
    fun `no value reaches the engines as a window longer than the hard stop`() {
        assertThat(SilenceAfter.window(24 * 60)).isEqualTo(SilenceAfter.HARD_STOP)
    }

    @Test
    fun `a negative value is the default, not Never`() {
        assertThat(SilenceAfter.sanitise(-1)).isEqualTo(SilenceAfter.DEFAULT_MINUTES)
        assertThat(SilenceAfter.window(-5)).isEqualTo(10.minutes)
    }

    @Test
    fun `every choice is in range, and the hard stop outlasts every finite one`() {
        assertThat(SilenceAfter.CHOICES).contains(SilenceAfter.DEFAULT_MINUTES)
        assertThat(SilenceAfter.CHOICES).contains(SilenceAfter.NEVER)
        SilenceAfter.CHOICES.forEach { minutes ->
            assertThat(minutes).isIn(SilenceAfter.MINUTES)
            assertThat(SilenceAfter.window(minutes)).isAtMost(SilenceAfter.HARD_STOP)
        }
        assertThat(SilenceAfter.CHOICES.filter { it != SilenceAfter.NEVER }.max().minutes)
            .isLessThan(SilenceAfter.HARD_STOP)
    }
}
