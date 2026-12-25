package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The contract lets `DISMISS_ALARM` carry "a deeplink to the alarm". Clockula
 * accepts its own scheme and parses it strictly: anything else falls through to
 * the search mode rather than being guessed at (M9 D20).
 */
class InteropDeepLinksTest {

    @Test
    fun `an alarm deeplink round-trips`() {
        val uri = InteropDeepLinks.alarm(7L)

        assertThat(listOf(uri, InteropDeepLinks.alarmId(uri)))
            .containsExactly("betterclock://alarm/7", 7L).inOrder()
    }

    @Test
    fun `a timer deeplink round-trips`() {
        assertThat(InteropDeepLinks.timerId(InteropDeepLinks.timer(7L))).isEqualTo(7L)
    }

    @Test
    fun `a null or empty URI names nothing`() {
        assertThat(listOf(InteropDeepLinks.alarmId(null), InteropDeepLinks.alarmId("")))
            .containsExactly(null, null)
    }

    @Test
    fun `a URI with no id names nothing`() {
        assertThat(InteropDeepLinks.alarmId("betterclock://alarm/")).isNull()
    }

    @Test
    fun `an id must be positive`() {
        assertThat(
            listOf(
                InteropDeepLinks.alarmId("betterclock://alarm/0"),
                InteropDeepLinks.alarmId("betterclock://alarm/-1"),
            ),
        ).containsExactly(null, null)
    }

    @Test
    fun `an id that overflows a Long names nothing and throws nothing`() {
        assertThat(InteropDeepLinks.alarmId("betterclock://alarm/99999999999999999999")).isNull()
    }

    @Test
    fun `a second path segment names nothing`() {
        assertThat(InteropDeepLinks.alarmId("betterclock://alarm/7/extra")).isNull()
    }

    @Test
    fun `the scheme and host are matched exactly, never case-insensitively`() {
        assertThat(InteropDeepLinks.alarmId("CLOCKULA://ALARM/7")).isNull()
    }

    @Test
    fun `a query or a fragment names nothing`() {
        assertThat(
            listOf(
                InteropDeepLinks.alarmId("betterclock://alarm/7?x=1"),
                InteropDeepLinks.alarmId("betterclock://alarm/7#frag"),
            ),
        ).containsExactly(null, null)
    }

    @Test
    fun `the two hosts never answer for each other`() {
        assertThat(
            listOf(
                InteropDeepLinks.timerId("betterclock://alarm/7"),
                InteropDeepLinks.alarmId("betterclock://timer/7"),
            ),
        ).containsExactly(null, null)
    }

    @Test
    fun `a single slash is not a deeplink`() {
        assertThat(InteropDeepLinks.alarmId("betterclock:/alarm/7")).isNull()
    }

    @Test
    fun `surrounding whitespace is trimmed, because data can arrive from a shell`() {
        assertThat(InteropDeepLinks.alarmId("  betterclock://alarm/7  ")).isEqualTo(7L)
    }
}
