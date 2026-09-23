package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Ringtones
import org.junit.jupiter.api.Test

/**
 * Both sanitisers stand between a string another process chose and a row in
 * this app's database. A label is cosmetic, so it is truncated; a URI names a
 * thing, so half of one is dropped rather than kept (M9 D9, D19).
 */
class InteropTextTest {

    @Test
    fun `a label is trimmed`() {
        assertThat(InteropText.label("  Gym  ")).isEqualTo("Gym")
    }

    @Test
    fun `a label loses every control character`() {
        assertThat(InteropText.label("a\nb\tc")).isEqualTo("abc")
    }

    @Test
    fun `a label loses an embedded NUL`() {
        assertThat(InteropText.label("a\u0000b")).isEqualTo("ab")
    }

    @Test
    fun `an overlong label is truncated rather than rejected`() {
        assertThat(InteropText.label("x".repeat(1_000))).hasLength(InteropLimits.MAX_LABEL_LENGTH)
    }

    @Test
    fun `an absent or blank label is the empty string`() {
        assertThat(listOf(InteropText.label(null), InteropText.label("   "))).containsExactly("", "")
    }

    @Test
    fun `the silent sentinel becomes the app's own silent URI`() {
        assertThat(InteropText.ringtoneUri("silent")).isEqualTo(Ringtones.SILENT_URI)
    }

    @Test
    fun `the silent sentinel is case-sensitive`() {
        assertThat(InteropText.ringtoneUri("SILENT")).isNull()
    }

    @Test
    fun `a content URI passes through unchanged`() {
        assertThat(InteropText.ringtoneUri("content://media/internal/audio/media/42"))
            .isEqualTo("content://media/internal/audio/media/42")
    }

    @Test
    fun `an android resource URI passes through unchanged`() {
        assertThat(InteropText.ringtoneUri("android.resource://de.jeanlucmakiola.clockula/2131"))
            .isEqualTo("android.resource://de.jeanlucmakiola.clockula/2131")
    }

    @Test
    fun `a URI is trimmed`() {
        assertThat(InteropText.ringtoneUri(" content://media/42 ")).isEqualTo("content://media/42")
    }

    @Test
    fun `a file URI is dropped`() {
        assertThat(InteropText.ringtoneUri("file:///sdcard/a.mp3")).isNull()
    }

    @Test
    fun `an http URI is dropped`() {
        assertThat(InteropText.ringtoneUri("http://example.com/a.mp3")).isNull()
    }

    @Test
    fun `a javascript URI is dropped`() {
        assertThat(InteropText.ringtoneUri("javascript:alert(1)")).isNull()
    }

    @Test
    fun `a bare filesystem path is dropped`() {
        assertThat(InteropText.ringtoneUri("/sdcard/a.mp3")).isNull()
    }

    @Test
    fun `an absent, empty or blank URI is dropped`() {
        val read = listOf(
            InteropText.ringtoneUri(null),
            InteropText.ringtoneUri(""),
            InteropText.ringtoneUri("   "),
        )

        assertThat(read).containsExactly(null, null, null)
    }

    @Test
    fun `an overlong URI is dropped rather than truncated`() {
        assertThat(InteropText.ringtoneUri("content://" + "x".repeat(3_000))).isNull()
    }

    @Test
    fun `a URI carrying a control character is dropped`() {
        assertThat(InteropText.ringtoneUri("content://media/4\n2")).isNull()
    }
}
