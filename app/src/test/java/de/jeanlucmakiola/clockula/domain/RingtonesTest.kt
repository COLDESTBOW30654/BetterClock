package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * `null` already means "inherit the app default", so silence needs a value of
 * its own — and a private scheme, so no provider URI can ever collide (M5 D18).
 */
class RingtonesTest {

    @Test
    fun `only the sentinel is silent`() {
        val answers = listOf(
            Ringtones.isSilent(Ringtones.SILENT_URI),
            Ringtones.isSilent(null),
            Ringtones.isSilent("content://media/42"),
        )

        assertThat(answers).containsExactly(true, false, false).inOrder()
    }

    @Test
    fun `the sentinel's scheme is the app's own`() {
        assertThat(Ringtones.SILENT_URI).startsWith("betterclock://")
    }

    @Test
    fun `normalise trims and turns blank into absent`() {
        val answers = listOf(
            Ringtones.normalise("  content://media/42  "),
            Ringtones.normalise(""),
            Ringtones.normalise("   "),
            Ringtones.normalise(null),
        )

        assertThat(answers).containsExactly("content://media/42", null, null, null).inOrder()
    }

    @Test
    fun `normalise passes the sentinel through unchanged`() {
        assertThat(Ringtones.normalise(Ringtones.SILENT_URI)).isEqualTo(Ringtones.SILENT_URI)
    }

    @Test
    fun `only the bundled sentinel is bundled, and it is neither silent nor a media source`() {
        assertThat(Ringtones.isBundled(Ringtones.TIMER_EXPIRED_URI)).isTrue()
        assertThat(Ringtones.isBundled(null)).isFalse()
        assertThat(Ringtones.isBundled("content://media/42")).isFalse()
        assertThat(Ringtones.isSilent(Ringtones.TIMER_EXPIRED_URI)).isFalse()
        assertThat(MediaSources.isMediaSource(Ringtones.TIMER_EXPIRED_URI)).isFalse()
    }

    @Test
    fun `the bundled sentinel is the app's own scheme and names no package`() {
        assertThat(Ringtones.TIMER_EXPIRED_URI).startsWith("betterclock://")
        assertThat(Ringtones.TIMER_EXPIRED_URI).doesNotContain("de.jeanlucmakiola")
    }
}
