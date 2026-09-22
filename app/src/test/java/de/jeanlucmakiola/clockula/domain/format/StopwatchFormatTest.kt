package de.jeanlucmakiola.clockula.domain.format

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * §5.1 — 14 cases. The big readout, split in two so the hundredths can be drawn
 * smaller than the seconds (D5). Its whole-second part *is* [ClockFormat.elapsed],
 * called rather than reimplemented, so the tab, the pill and the timer row can
 * never disagree about what a duration reads.
 */
class StopwatchFormatTest {

    /** #10 and #12's table: the boundaries the two halves have to agree on. */
    private val table: List<Duration> = listOf(
        Duration.ZERO,
        1.milliseconds,
        999.milliseconds,
        1.seconds,
        59_999.milliseconds,
        1.hours,
        100.hours,
    )

    /** §5.1 #1 */
    @Test
    fun `zero reads as zero with two zero hundredths`() {
        val readout = StopwatchFormat.readout(Duration.ZERO)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "0:00", hundredths = "00"))
    }

    /** §5.1 #2 */
    @Test
    fun `one and twenty-three hundredths of a second reads its hundredths`() {
        val readout = StopwatchFormat.readout(1_230.milliseconds)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "0:01", hundredths = "23"))
    }

    /** §5.1 #3 */
    @Test
    fun `the last hundredth before a minute still reads under the minute`() {
        val readout = StopwatchFormat.readout(59_990.milliseconds)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "0:59", hundredths = "99"))
    }

    /** §5.1 #4 */
    @Test
    fun `exactly a minute rolls the major field and resets the hundredths`() {
        val readout = StopwatchFormat.readout(60.seconds)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "1:00", hundredths = "00"))
    }

    /** §5.1 #5 */
    @Test
    fun `exactly an hour grows the major field to hours`() {
        val readout = StopwatchFormat.readout(1.hours)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "1:00:00", hundredths = "00"))
    }

    /** §5.1 #6 */
    @Test
    fun `an hour two minutes and three and a bit seconds reads every field`() {
        val readout = StopwatchFormat.readout(1.hours + 2.minutes + 3_450.milliseconds)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "1:02:03", hundredths = "45"))
    }

    /** §5.1 #7 */
    @Test
    fun `a negative duration reads as zero and never as a minus sign`() {
        val readout = StopwatchFormat.readout(-5.seconds)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "0:00", hundredths = "00"))
    }

    /** §5.1 #8 */
    @Test
    fun `the last millisecond before a second is truncated, never rounded up`() {
        val readout = StopwatchFormat.readout(999.milliseconds)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "0:00", hundredths = "99"))
    }

    /** §5.1 #9 */
    @Test
    fun `the hundredths truncate too`() {
        val readout = StopwatchFormat.readout(1_009.milliseconds)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "0:01", hundredths = "00"))
    }

    /** §5.1 #10 */
    @Test
    fun `the major field is ClockFormat's elapsed, called and not reimplemented`() {
        val majors = table.map { StopwatchFormat.readout(it).major }

        assertThat(majors).isEqualTo(table.map(ClockFormat::elapsed))
    }

    /** §5.1 #11 */
    @Test
    fun `every millisecond remainder yields exactly two ASCII digits`() {
        val hundredths = (0..999).map { StopwatchFormat.readout(it.milliseconds).hundredths }

        assertThat(hundredths.filterNot { it.length == 2 && it.all { c -> c in '0'..'9' } }).isEmpty()
    }

    /** §5.1 #12 */
    @Test
    fun `precise is the two halves joined by a point`() {
        val joined = table.map { StopwatchFormat.readout(it) }.map { "${it.major}.${it.hundredths}" }

        assertThat(table.map(StopwatchFormat::precise)).isEqualTo(joined)
    }

    /** §5.1 #13 */
    @Test
    fun `a hundred hours is neither padded nor wrapped at a day`() {
        val readout = StopwatchFormat.readout(100.hours)

        assertThat(readout.major).isEqualTo("100:00:00")
    }

    /** §5.1 #14 */
    @Test
    fun `a day reads as twenty-four hours`() {
        val readout = StopwatchFormat.readout(24.hours)

        assertThat(readout).isEqualTo(StopwatchReadout(major = "24:00:00", hundredths = "00"))
    }
}
