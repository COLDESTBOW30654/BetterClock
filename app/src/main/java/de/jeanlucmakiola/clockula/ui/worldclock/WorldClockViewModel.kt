package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.domain.Zones
import de.jeanlucmakiola.clockula.domain.worldclock.WorldClocks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The tab's state, the picker's state and every verb. There is **no engine**:
 * a world clock schedules nothing, wakes nothing and rings nothing, so each
 * verb is a plain repository or preference write with nothing to actuate
 * afterwards (D1).
 */
@HiltViewModel
class WorldClockViewModel @Inject internal constructor(
    private val worldClocks: WorldClockRepository,
    private val settings: SettingsPrefs,
    private val source: WorldClockSource,
) : ViewModel() {

    /** Null while the picker is closed; the mode it was opened in while it is open. */
    private val mode = MutableStateFlow<ZonePickerMode?>(null)

    private val query = MutableStateFlow("")

    /** One per screen resume; see [onResumed]. Buffered, so a send never suspends. */
    private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** `WhileSubscribed(5_000)`, seeded [WorldClockUiState.Loading]. */
    internal val state: StateFlow<WorldClockUiState> = source.state(refreshes)
        // `WhileSubscribed`, not `Eagerly`: the upstream is a ticker and
        // eager sharing would keep it running with nobody looking. The timeout
        // is what gives rotation its resilience, as on every other tab.
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
            WorldClockUiState.Loading,
        )

    /**
     * Null while the picker is closed. Shared eagerly, because while it is
     * closed the upstream is a single `null` and costs nothing — and when it
     * opens the catalog build should already be under way rather than waiting
     * for the dialog's first composition.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val picker: StateFlow<ZonePickerUiState?> = mode
        .flatMapLatest { open -> if (open == null) flowOf(null) else source.pickerState(open, query) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onOpenAddPicker() = openPicker(ZonePickerMode.ADD)

    fun onOpenHomePicker() = openPicker(ZonePickerMode.HOME)

    /** Closes the picker and clears the query, so re-opening starts blank. */
    fun onDismissPicker() {
        mode.value = null
        query.value = ""
    }

    fun onQueryChange(query: String) {
        this.query.value = query
    }

    /**
     * ADD: adds the zone, idempotently, and refuses past [WorldClocks.MAX].
     * HOME: stores it as `home_zone_id`. Both close the picker. A blank or
     * non-IANA id writes nothing and does not throw.
     */
    fun onPickZone(zoneId: String) {
        val open = mode.value ?: return
        val normalised = Zones.normalise(zoneId)
        onDismissPicker()
        if (normalised == null) return
        viewModelScope.launch {
            when (open) {
                ZonePickerMode.ADD -> addZone(normalised)
                ZonePickerMode.HOME -> settings.setHomeZoneId(normalised)
            }
        }
    }

    /** HOME only: clears `home_zone_id`, so home follows the device again. */
    fun onPickDeviceZone() {
        onDismissPicker()
        viewModelScope.launch { settings.setHomeZoneId(null) }
    }

    fun onRemove(id: Long) {
        viewModelScope.launch { worldClocks.remove(id) }
    }

    fun onMoveUp(id: Long) = move(id, WorldClocks::moveUp)

    fun onMoveDown(id: Long) = move(id, WorldClocks::moveDown)

    /** From the drag. Writes the order it is given, through `WorldClockRepository.reorder`. */
    fun onReorder(idsInOrder: List<Long>) {
        viewModelScope.launch { worldClocks.reorder(idsInOrder) }
    }

    private fun openPicker(open: ZonePickerMode) {
        query.value = ""
        mode.value = open
    }

    /**
     * The cap is enforced here rather than in the repository: a zone the tab
     * already holds is not a twenty-fifth city, and `add` is idempotent on
     * `zone_id`, so re-picking one must keep working at the limit.
     */
    private suspend fun addZone(zoneId: String) {
        val stored = worldClocks.worldClocks().first()
        if (stored.size >= WorldClocks.MAX && stored.none { it.zoneId == zoneId }) return
        worldClocks.add(zoneId)
    }

    /** A move that changes nothing writes nothing — a no-op is not a reorder. */
    private fun move(id: Long, moved: (List<Long>, Long) -> List<Long>) {
        viewModelScope.launch {
            val ids = worldClocks.worldClocks().first().map { it.id }
            val reordered = moved(ids, id)
            if (reordered != ids) worldClocks.reorder(reordered)
        }
    }

    /**
     * The screen came back. Re-reads the clock, the zone and the names at once
     * rather than at the next minute: a language change recreates the activity
     * but not this ViewModel, and announces itself with no broadcast.
     */
    fun onResumed() {
        refreshes.tryEmit(Unit)
    }

    private companion object {
        /** The window a rotation has to re-subscribe in before the ticker is dropped. */
        const val SUBSCRIPTION_GRACE_MS = 5_000L
    }
}
