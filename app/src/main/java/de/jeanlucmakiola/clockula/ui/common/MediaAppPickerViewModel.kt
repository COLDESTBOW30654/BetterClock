package de.jeanlucmakiola.clockula.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.ringtones.MediaLibrary
import de.jeanlucmakiola.clockula.domain.MediaApp
import de.jeanlucmakiola.clockula.domain.MediaEntry
import de.jeanlucmakiola.clockula.domain.MediaSourceRef
import de.jeanlucmakiola.clockula.domain.MediaSources
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MediaAppPickerUiState(
    val loading: Boolean = true,
    /** Every app that shares a library; the first level of the picker. */
    val apps: List<MediaApp> = emptyList(),
    /** The app being browsed; null while choosing one. */
    val app: MediaApp? = null,
    /** The folders entered inside [app], outermost first. */
    val trail: List<MediaEntry> = emptyList(),
    val entries: List<MediaEntry> = emptyList(),
    /** [app] would not share this level of its library. */
    val refused: Boolean = false,
)

/**
 * "Choose from a music app…": pick an app, walk its library, take a playable
 * item — or take "resume", which plays whatever that app last played. The
 * result is a [MediaSources] URI, stored exactly where a ringtone URI is.
 *
 * Its own ViewModel rather than a fourth job for each editor's: the three
 * hosts (alarm, timer, settings) only ever see the URI it hands back.
 */
@HiltViewModel
class MediaAppPickerViewModel @Inject internal constructor(
    private val library: MediaLibrary,
) : ViewModel() {

    private val _state = MutableStateFlow(MediaAppPickerUiState())

    val state: StateFlow<MediaAppPickerUiState> = _state.asStateFlow()

    /** The level being loaded; a newer navigation supersedes it. */
    private var loading: Job? = null

    /** Whether the picker is showing; a rotation re-runs [onOpen] while it is. */
    private var open: Boolean = false

    /**
     * Back to the app list, freshly read — apps come and go between openings.
     * A no-op while already open, so a rotation keeps the user where they had
     * browsed to.
     */
    fun onOpen() {
        if (open) return
        open = true
        library.release()
        _state.value = MediaAppPickerUiState()
        load { MediaAppPickerUiState(loading = false, apps = library.apps()) }
    }

    fun onAppChosen(app: MediaApp) = browse(app, trail = emptyList())

    fun onFolderOpened(folder: MediaEntry) {
        val current = _state.value
        val app = current.app ?: return
        browse(app, current.trail + folder)
    }

    /** Up one level. False at the app list, where back means leaving the picker. */
    fun onBack(): Boolean {
        val current = _state.value
        val app = current.app ?: return false
        if (current.trail.isEmpty()) {
            loading?.cancel()
            library.release()
            _state.value = current.copy(loading = false, app = null, entries = emptyList(), refused = false)
        } else {
            browse(app, current.trail.dropLast(1))
        }
        return true
    }

    /** The URI for [entry], or for "resume" when [entry] is null; null while no app is open. */
    fun uriFor(entry: MediaEntry?): String? {
        val app = _state.value.app ?: return null
        return MediaSources.encode(MediaSourceRef(app = app, mediaId = entry?.id, title = entry?.title.orEmpty()))
    }

    fun onClose() {
        open = false
        loading?.cancel()
        library.release()
    }

    override fun onCleared() {
        library.release()
        super.onCleared()
    }

    private fun browse(app: MediaApp, trail: List<MediaEntry>) {
        _state.value = _state.value.copy(loading = true, app = app, trail = trail, entries = emptyList(), refused = false)
        load {
            val children = library.children(app, trail.lastOrNull()?.id)
            _state.value.copy(
                loading = false,
                entries = children.orEmpty().filter { it.browsable || it.playable },
                refused = children == null,
            )
        }
    }

    private fun load(block: suspend () -> MediaAppPickerUiState) {
        loading?.cancel()
        loading = viewModelScope.launch { _state.value = block() }
    }
}
