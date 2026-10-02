package de.jeanlucmakiola.clockula.ui.common

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.MediaApp
import de.jeanlucmakiola.clockula.domain.MediaEntry
import de.jeanlucmakiola.clockula.domain.MediaSources
import de.jeanlucmakiola.clockula.testing.FakeMediaLibrary
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

class MediaAppPickerViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val player = MediaApp("org.example.player", "org.example.player.Library", "Player")
    private val streamer = MediaApp("com.example.stream", "com.example.stream.Browse", "Streamer")

    private val playlists = MediaEntry("playlists", "Playlists", null, browsable = true, playable = false)
    private val morning = MediaEntry("pl:1", "Morning", "12 songs", browsable = true, playable = true)
    private val song = MediaEntry("song:7", "Sunrise", "Artist", browsable = false, playable = true)
    private val junk = MediaEntry("junk", "Neither", null, browsable = false, playable = false)

    private val library = FakeMediaLibrary(
        apps = listOf(player, streamer),
        libraries = mapOf(
            player to mapOf(
                null to listOf(playlists, junk),
                "playlists" to listOf(morning),
                "pl:1" to listOf(song),
            ),
        ),
    )

    private fun opened() = MediaAppPickerViewModel(library).also { it.onOpen() }

    @Test
    fun `opening lists the apps that share a library`() = runTest(main.dispatcher) {
        val state = opened().state.value

        assertThat(state.loading).isFalse()
        assertThat(state.app).isNull()
        assertThat(state.apps).containsExactly(player, streamer).inOrder()
    }

    @Test
    fun `an app's root drops entries that are neither folders nor playable`() = runTest(main.dispatcher) {
        val viewModel = opened()

        viewModel.onAppChosen(player)

        assertThat(viewModel.state.value.entries).containsExactly(playlists)
        assertThat(viewModel.state.value.refused).isFalse()
    }

    @Test
    fun `an app that will not share says so`() = runTest(main.dispatcher) {
        val viewModel = opened()

        viewModel.onAppChosen(streamer)

        assertThat(viewModel.state.value.refused).isTrue()
        assertThat(viewModel.state.value.entries).isEmpty()
    }

    @Test
    fun `folders nest and back climbs out of them, then out of the app`() = runTest(main.dispatcher) {
        val viewModel = opened()
        viewModel.onAppChosen(player)
        viewModel.onFolderOpened(playlists)
        viewModel.onFolderOpened(morning)

        assertThat(viewModel.state.value.trail).containsExactly(playlists, morning).inOrder()
        assertThat(viewModel.state.value.entries).containsExactly(song)

        assertThat(viewModel.onBack()).isTrue()
        assertThat(viewModel.state.value.entries).containsExactly(morning)
        assertThat(viewModel.onBack()).isTrue()
        assertThat(viewModel.state.value.trail).isEmpty()
        assertThat(viewModel.onBack()).isTrue()
        assertThat(viewModel.state.value.app).isNull()
        assertThat(viewModel.onBack()).isFalse()
    }

    @Test
    fun `a chosen item encodes the app, the id and the title`() = runTest(main.dispatcher) {
        val viewModel = opened()
        viewModel.onAppChosen(player)

        val ref = MediaSources.decode(viewModel.uriFor(song))!!

        assertThat(ref.app).isEqualTo(player)
        assertThat(ref.mediaId).isEqualTo("song:7")
        assertThat(ref.title).isEqualTo("Sunrise")
    }

    @Test
    fun `resume encodes no media id, and nothing is chosen before an app is`() = runTest(main.dispatcher) {
        val viewModel = opened()
        assertThat(viewModel.uriFor(null)).isNull()

        viewModel.onAppChosen(player)

        assertThat(MediaSources.decode(viewModel.uriFor(null))!!.mediaId).isNull()
    }

    @Test
    fun `reopening while open keeps the place, reopening after close starts over`() = runTest(main.dispatcher) {
        val viewModel = opened()
        viewModel.onAppChosen(player)

        viewModel.onOpen()
        assertThat(viewModel.state.value.app).isEqualTo(player)

        viewModel.onClose()
        viewModel.onOpen()
        assertThat(viewModel.state.value.app).isNull()
    }
}
