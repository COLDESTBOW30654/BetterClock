package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * A [TimeOfDay] is always valid once built; [TimeOfDay.clamped] is the forgiving
 * door that a stored row or an M9 intent extra comes through.
 */
class TimeOfDayTest {

    @Test
    fun `a valid time holds its values`() {
        val time = TimeOfDay(7, 30)

        assertThat(time.hour).isEqualTo(7)
        assertThat(time.minute).isEqualTo(30)
        assertThat(time.minutesOfDay).isEqualTo(450)
    }

    @Test
    fun `midnight and the last minute of the day are valid`() {
        assertThat(TimeOfDay(0, 0).minutesOfDay).isEqualTo(0)
        assertThat(TimeOfDay(23, 59).minutesOfDay).isEqualTo(1439)
    }

    @Test
    fun `an out-of-range hour is rejected`() {
        assertThrows<IllegalArgumentException> { TimeOfDay(24, 0) }
        assertThrows<IllegalArgumentException> { TimeOfDay(-1, 0) }
    }

    @Test
    fun `an out-of-range minute is rejected`() {
        assertThrows<IllegalArgumentException> { TimeOfDay(0, 60) }
        assertThrows<IllegalArgumentException> { TimeOfDay(0, -1) }
    }

    @Test
    fun `clamped never throws`() {
        assertThat(TimeOfDay.clamped(99, 99)).isEqualTo(TimeOfDay(23, 59))
        assertThat(TimeOfDay.clamped(-5, -5)).isEqualTo(TimeOfDay(0, 0))
        assertThat(TimeOfDay.clamped(7, 30)).isEqualTo(TimeOfDay(7, 30))
    }
}
