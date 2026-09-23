package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * `SET_TIMER`. A length is a future ring, so an out-of-range one is dropped and
 * the setup panel opens rather than a timer of some other length starting
 * (M9 D5, D7).
 */
class SetTimerParsingTest {

    private fun parse(vararg pairs: Pair<String, Any?>): AlarmClockRequest.SetTimer =
        AlarmClockRequests.parse(
            AlarmClockContract.ACTION_SET_TIMER,
            dataUri = null,
            extras = IntentExtras(mapOf(*pairs)),
        ) as AlarmClockRequest.SetTimer

    private val length = AlarmClockContract.EXTRA_LENGTH
    private val message = AlarmClockContract.EXTRA_MESSAGE
    private val skipUi = AlarmClockContract.EXTRA_SKIP_UI

    @Test
    fun `a length in seconds becomes a duration`() {
        assertThat(parse(length to 300).length).isEqualTo(5.minutes)
    }

    @Test
    fun `one second is accepted`() {
        assertThat(parse(length to 1).length).isEqualTo(1.seconds)
    }

    @Test
    fun `twenty-four hours is accepted`() {
        assertThat(parse(length to 86_400).length).isEqualTo(24.hours)
    }

    @Test
    fun `a zero length is dropped`() {
        assertThat(parse(length to 0).length).isNull()
    }

    @Test
    fun `a negative length is dropped`() {
        assertThat(parse(length to -1).length).isNull()
    }

    @Test
    fun `a length past twenty-four hours is dropped, never clamped`() {
        assertThat(parse(length to 86_401).length).isNull()
    }

    @Test
    fun `the largest possible length is dropped`() {
        assertThat(parse(length to Int.MAX_VALUE).length).isNull()
    }

    @Test
    fun `a length sent as a String is not a length`() {
        assertThat(parse(length to "300").length).isNull()
    }

    @Test
    fun `an absent length is no length`() {
        assertThat(parse().length).isNull()
    }

    @Test
    fun `no length forces skipUi off`() {
        assertThat(parse(skipUi to true).skipUi).isFalse()
    }

    @Test
    fun `a valid length keeps the skipUi the caller asked for`() {
        assertThat(parse(length to 300, skipUi to true).skipUi).isTrue()
    }

    @Test
    fun `a message becomes a sanitised label, and an absent one an empty label`() {
        val labels = listOf(
            parse(length to 300, message to "  Pasta\n").label,
            parse(length to 300).label,
        )

        assertThat(labels).containsExactly("Pasta", "").inOrder()
    }

    @Test
    fun `an overlong message is truncated`() {
        assertThat(parse(length to 300, message to "x".repeat(1_000)).label)
            .hasLength(InteropLimits.MAX_LABEL_LENGTH)
    }

    @Test
    fun `the contract's length range is the app's own timer clamp`() {
        val ends = listOf(
            InteropLimits.TIMER_SECONDS.first.seconds,
            InteropLimits.TIMER_SECONDS.last.seconds,
        )

        assertThat(ends).containsExactly(TimerPresets.MIN, TimerPresets.MAX).inOrder()
    }
}
