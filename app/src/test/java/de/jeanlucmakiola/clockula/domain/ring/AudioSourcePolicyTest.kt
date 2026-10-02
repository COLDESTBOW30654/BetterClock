package de.jeanlucmakiola.clockula.domain.ring

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.jeanlucmakiola.clockula.domain.MediaApp
import de.jeanlucmakiola.clockula.domain.MediaSourceRef
import de.jeanlucmakiola.clockula.domain.MediaSources
import de.jeanlucmakiola.clockula.domain.Ringtones
import org.junit.jupiter.api.Test

/**
 * The fallback chain, as a value a JVM test can enumerate. Silence is an empty
 * list — which is exactly what forces vibration, so a "silent" alarm still does
 * something (M5 D18).
 */
class AudioSourcePolicyTest {

    @Test
    fun `no override falls through to the device's own defaults`() {
        val sources = AudioSourcePolicy.sourcesFor(null)

        assertThat(sources)
            .containsExactly(RingtoneSourceKind.DEVICE_DEFAULT, RingtoneSourceKind.BUILT_IN_DEFAULT)
            .inOrder()
    }

    @Test
    fun `a blank override is no override`() {
        val sources = AudioSourcePolicy.sourcesFor("   ")

        assertThat(sources)
            .containsExactly(RingtoneSourceKind.DEVICE_DEFAULT, RingtoneSourceKind.BUILT_IN_DEFAULT)
            .inOrder()
    }

    @Test
    fun `a chosen sound is tried first, with the defaults behind it`() {
        val sources = AudioSourcePolicy.sourcesFor("content://media/42")

        assertThat(sources).containsExactly(
            RingtoneSourceKind.ALARM_OWN,
            RingtoneSourceKind.DEVICE_DEFAULT,
            RingtoneSourceKind.BUILT_IN_DEFAULT,
        ).inOrder()
    }

    @Test
    fun `a music app's sound is tried first, with the defaults behind it`() {
        val uri = MediaSources.encode(
            MediaSourceRef(MediaApp("org.example.player", "org.example.player.Library", "Player"), "id", "Song"),
        )

        assertThat(AudioSourcePolicy.sourcesFor(uri)).containsExactly(
            RingtoneSourceKind.MEDIA_APP,
            RingtoneSourceKind.DEVICE_DEFAULT,
            RingtoneSourceKind.BUILT_IN_DEFAULT,
        ).inOrder()
    }

    @Test
    fun `the silent sentinel offers no audio source at all`() {
        val sources = AudioSourcePolicy.sourcesFor(Ringtones.SILENT_URI)

        assertThat(sources).isEmpty()
    }

    @Test
    fun `an alarm with no audio source still vibrates`() {
        val sources = AudioSourcePolicy.sourcesFor(Ringtones.SILENT_URI)

        val required = RingFallbackPolicy.vibrationRequired(
            audioAvailable = sources.isNotEmpty(),
            vibrateSetting = false,
        )

        assertThat(required).isTrue()
    }

    @Test
    fun `the alarm's own sound is never repeated and never behind a default`() {
        val inputs = listOf(null, "", "content://media/42", Ringtones.SILENT_URI)

        for (input in inputs) {
            val positions = AudioSourcePolicy.sourcesFor(input)
                .withIndex()
                .filter { it.value == RingtoneSourceKind.ALARM_OWN }
                .map { it.index }

            assertWithMessage("ALARM_OWN positions for %s", input)
                .that(positions)
                .isAnyOf(emptyList<Int>(), listOf(0))
        }
    }
}
