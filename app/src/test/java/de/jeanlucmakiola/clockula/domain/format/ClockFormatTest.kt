package de.jeanlucmakiola.clockula.domain.format

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The readout's grammar: `M:SS` under an hour, `H:MM:SS` at or above it, hours
 * never wrapped, countdowns rounded *up* so a live timer never reads `0:00`,
 * elapsed truncated so a stopwatch never runs ahead of reality.
 */
class ClockFormatTest {

    @Test
    fun `a countdown at zero reads zero`() {
        assertThat(ClockFormat.countdown(Duration.ZERO)).isEqualTo("0:00")
    }

    @Test
    fun `a countdown of one second has a leading zero on the seconds only`() {
        assertThat(ClockFormat.countdown(1.seconds)).isEqualTo("0:01")
    }

    @Test
    fun `a countdown just under a minute stays in the minute form`() {
        assertThat(ClockFormat.countdown(59.seconds)).isEqualTo("0:59")
    }

    @Test
    fun `a countdown of a whole minute rolls the minutes`() {
        assertThat(ClockFormat.countdown(60.seconds)).isEqualTo("1:00")
    }

    @Test
    fun `a countdown just under an hour keeps two columns`() {
        assertThat(ClockFormat.countdown(59.minutes + 59.seconds)).isEqualTo("59:59")
    }

    @Test
    fun `a countdown of an hour grows the hour column`() {
        assertThat(ClockFormat.countdown(1.hours)).isEqualTo("1:00:00")
    }

    @Test
    fun `a countdown over an hour zero-pads the minutes`() {
        assertThat(ClockFormat.countdown(1.hours + 2.minutes + 3.seconds)).isEqualTo("1:02:03")
    }

    @Test
    fun `a countdown past a day does not wrap the hours`() {
        assertThat(ClockFormat.countdown(25.hours)).isEqualTo("25:00:00")
    }

    @Test
    fun `the hour column is unbounded`() {
        assertThat(ClockFormat.countdown(999.hours)).isEqualTo("999:00:00")
    }

    @Test
    fun `a countdown rounds up to the next whole second`() {
        val readouts = listOf(1.milliseconds, 999.milliseconds, 1500.milliseconds)
            .map(ClockFormat::countdown)

        assertThat(readouts).containsExactly("0:01", "0:01", "0:02").inOrder()
    }

    @Test
    fun `a negative countdown reads zero rather than throwing`() {
        assertThat(ClockFormat.countdown((-5).seconds)).isEqualTo("0:00")
    }

    @Test
    fun `an elapsed reading at zero reads zero`() {
        assertThat(ClockFormat.elapsed(Duration.ZERO)).isEqualTo("0:00")
    }

    @Test
    fun `an elapsed reading truncates to whole seconds`() {
        val readouts = listOf(999.milliseconds, 1999.milliseconds).map(ClockFormat::elapsed)

        assertThat(readouts).containsExactly("0:00", "0:01").inOrder()
    }

    @Test
    fun `an elapsed reading over an hour truncates rather than rounding up`() {
        assertThat(ClockFormat.elapsed(1.hours + 999.milliseconds)).isEqualTo("1:00:00")
    }

    @Test
    fun `a negative elapsed reading reads zero rather than throwing`() {
        assertThat(ClockFormat.elapsed((-5).seconds)).isEqualTo("0:00")
    }

    @Test
    fun `both readouts stay in ASCII digits under a locale with its own numerals`() {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        try {
            val value = 1.hours + 2.minutes + 3.seconds

            val readouts = listOf(ClockFormat.countdown(value), ClockFormat.elapsed(value))

            assertThat(readouts).containsExactly("1:02:03", "1:02:03")
        } finally {
            Locale.setDefault(original)
        }
    }
}
