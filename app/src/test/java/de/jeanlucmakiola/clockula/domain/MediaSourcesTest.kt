package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * A media source lives in the same string column as every other sound, so its
 * encoding has to survive anything a library can name — and decoding has to
 * refuse, not throw, on anything else.
 */
class MediaSourcesTest {

    private val app = MediaApp("org.videolan.vlc", "org.videolan.vlc.MediaBrowserService", "VLC")

    @Test
    fun `a chosen item survives the round trip`() {
        val ref = MediaSourceRef(app, mediaId = "playlist:42", title = "Morning & Rise = 100%")

        assertThat(MediaSources.decode(MediaSources.encode(ref))).isEqualTo(ref)
    }

    @Test
    fun `resume carries no media id`() {
        val ref = MediaSourceRef(app, mediaId = null, title = "")

        assertThat(MediaSources.decode(MediaSources.encode(ref))).isEqualTo(ref)
    }

    @Test
    fun `ids and titles with reserved characters, unicode and spaces survive`() {
        val ref = MediaSourceRef(app, mediaId = "a b/c?d#e&f=g+h", title = "Morgenstimmung — Grieg ✿")

        assertThat(MediaSources.decode(MediaSources.encode(ref))).isEqualTo(ref)
    }

    @Test
    fun `the encoded form is recognised and other sounds are not`() {
        val uri = MediaSources.encode(MediaSourceRef(app, mediaId = "x", title = "X"))

        assertThat(MediaSources.isMediaSource(uri)).isTrue()
        assertThat(MediaSources.isMediaSource("content://media/1")).isFalse()
        assertThat(MediaSources.isMediaSource(Ringtones.SILENT_URI)).isFalse()
        assertThat(MediaSources.isMediaSource(null)).isFalse()
    }

    @Test
    fun `anything malformed decodes to null`() {
        val inputs = listOf(
            null,
            "content://media/1",
            Ringtones.SILENT_URI,
            MediaSources.PREFIX,
            MediaSources.PREFIX + "svc=x",
            MediaSources.PREFIX + "pkg=x",
            MediaSources.PREFIX + "pkg=%zz&svc=y",
        )

        for (input in inputs) assertThat(MediaSources.decode(input)).isNull()
    }
}
