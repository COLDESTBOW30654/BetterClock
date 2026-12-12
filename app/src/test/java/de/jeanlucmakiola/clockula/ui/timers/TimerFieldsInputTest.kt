package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.ui.text.input.TextFieldValue
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** #31: what the hours, minutes and seconds boxes add up to, and how a box takes what is typed. */
class TimerFieldsInputTest {

    private fun total(h: String, m: String, s: String): Duration =
        fieldsDuration(TextFieldValue(h), TextFieldValue(m), TextFieldValue(s))

    @Test
    fun `empty boxes add up to nothing`() {
        assertThat(total("", "", "")).isEqualTo(Duration.ZERO)
    }

    @Test
    fun `each box counts in its own unit`() {
        assertThat(total("1", "30", "15")).isEqualTo(1.hours + 30.minutes + 15.seconds)
    }

    @Test
    fun `minutes and seconds are not clamped to 59, as on the keypad`() {
        assertThat(total("", "90", "90")).isEqualTo(91.minutes + 30.seconds)
    }

    @Test
    fun `the largest boxes are 99 hours, 99 minutes and 99 seconds`() {
        assertThat(total("99", "99", "99")).isEqualTo(99.hours + 99.minutes + 99.seconds)
    }

    @Test
    fun `a box keeps digits only, at most two`() {
        assertThat(listOf(nextFieldText("", "4"), nextFieldText("4", "4a2"), nextFieldText("", "-7")))
            .containsExactly("4", "42", "7").inOrder()
    }

    @Test
    fun `typing into a full box starts it again with the new digit`() {
        assertThat(nextFieldText("05", "053")).isEqualTo("3")
    }

    @Test
    fun `a digit typed into the middle of a full box replaces it too`() {
        assertThat(nextFieldText("05", "035")).isEqualTo("3")
    }
}
