package de.jeanlucmakiola.clockula.domain.timer

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * §5.7 — 17 cases. The keypad as a pure state machine over a digit string,
 * shifting in from the right. `toDuration` reads the digits as
 * `h*3600 + m*60 + s` **without clamping minutes or seconds to 59**, which is
 * Google Clock's forgiving behaviour (D23).
 */
class TimerDurationEntryTest {

    private fun typed(digits: String): TimerDurationEntry =
        digits.fold(TimerDurationEntry()) { entry, digit -> entry.plusDigit(digit) }

    /** §5.7 #1 */
    @Test
    fun `a fresh entry is empty and reads zero`() {
        val entry = TimerDurationEntry()

        assertThat(listOf(entry.isEmpty, entry.display, entry.duration))
            .containsExactly(true, "0:00:00", Duration.ZERO)
            .inOrder()
    }

    /** §5.7 #2 */
    @Test
    fun `one digit lands in the seconds place`() {
        assertThat(typed("5").display).isEqualTo("0:00:05")
    }

    /** §5.7 #3 */
    @Test
    fun `the next digit shifts the first one left`() {
        assertThat(typed("53").display).isEqualTo("0:00:53")
    }

    /** §5.7 #4 */
    @Test
    fun `six digits fill the readout and a seventh is ignored`() {
        assertThat(typed("1234567").display).isEqualTo("12:34:56")
    }

    /** §5.7 #5 */
    @Test
    fun `a leading zero into an empty entry is ignored`() {
        val entry = TimerDurationEntry().plusDigit('0')

        assertThat(entry.isEmpty to entry.display).isEqualTo(true to "0:00:00")
    }

    /** §5.7 #6 */
    @Test
    fun `backspace shifts the digits right by one`() {
        assertThat(typed("130").backspace().display).isEqualTo("0:00:13")
    }

    /** §5.7 #7 */
    @Test
    fun `backspace on an empty entry is a no-op`() {
        assertThat(TimerDurationEntry().backspace()).isEqualTo(TimerDurationEntry())
    }

    /** §5.7 #8 */
    @Test
    fun `clearing empties the entry`() {
        assertThat(typed("1234").cleared().isEmpty).isTrue()
    }

    /** §5.7 #9 */
    @Test
    fun `a non-digit is ignored`() {
        assertThat(typed("1").plusDigit('a')).isEqualTo(typed("1"))
    }

    /** §5.7 #10 */
    @Test
    fun `ninety-nine seconds is ninety-nine seconds, not one thirty-nine`() {
        assertThat(typed("99").duration).isEqualTo(99.seconds)
    }

    /** §5.7 #11 */
    @Test
    fun `minutes are not clamped to fifty-nine either`() {
        assertThat(typed("9999").duration).isEqualTo(99.minutes + 99.seconds)
    }

    /** §5.7 #12 */
    @Test
    fun `an hour and a half reads as ninety minutes`() {
        assertThat(typed("13000").duration).isEqualTo(90.minutes)
    }

    /** §5.7 #13 */
    @Test
    fun `an empty entry cannot start`() {
        assertThat(TimerDurationEntry().canStart).isFalse()
    }

    /** §5.7 #14 */
    @Test
    fun `six typed zeroes cannot start`() {
        assertThat(typed("000000").canStart).isFalse()
    }

    /** §5.7 #15 */
    @Test
    fun `a duration past twenty-four hours cannot start`() {
        assertThat(typed("999999").canStart).isFalse()
    }

    /** §5.7 #16 */
    @Test
    fun `one second and twenty-four hours are both startable`() {
        val edges = listOf(typed("1"), typed("240000"))

        assertThat(edges.map { it.duration to it.canStart })
            .containsExactly(1.seconds to true, 24.hours to true)
            .inOrder()
    }

    /** §5.7 #17 */
    @Test
    fun `the readout uses ASCII digits under a locale with its own numerals`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))

            assertThat(typed("123456").display).isEqualTo("12:34:56")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `the per-unit segments keep their own leading zero unlike display`() {
        val entry = typed("130")

        assertThat(listOf(entry.hoursSegment, entry.minutesSegment, entry.secondsSegment))
            .containsExactly("00", "01", "30")
            .inOrder()
    }

    @Test
    fun `the double-zero key shifts in two zeroes at once`() {
        assertThat(typed("5").plusDoubleZero()).isEqualTo(typed("500"))
    }

    @Test
    fun `a double zero into an empty entry is ignored, same as a single leading zero`() {
        assertThat(TimerDurationEntry().plusDoubleZero()).isEqualTo(TimerDurationEntry())
    }
}
