package de.jeanlucmakiola.clockula.ui.worldclock

import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.zones.ZoneDirectory
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.domain.worldclock.HomeZone
import de.jeanlucmakiola.clockula.domain.worldclock.LocalClock
import de.jeanlucmakiola.clockula.domain.worldclock.WorldClocks
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneEntry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Repository + prefs + directory + clocks + ticker → the tab's state. */
@Singleton
internal class WorldClockSource @Inject constructor(
    private val worldClocks: WorldClockRepository,
    private val settings: SettingsPrefs,
    private val directory: ZoneDirectory,
    private val zones: ZoneProvider,
    private val wallClock: WallClock,
    private val ticker: Ticker,
) {
    /** What the picker needs before it can draw a row; null while it is still being built. */
    private data class Catalog(val entries: List<ZoneEntry>, val deviceCity: String)

    private val storedHomeZoneId: Flow<String?> =
        settings.defaults.map { it.homeZoneId }.distinctUntilChanged()

    /** The two settings the tab reads, from one subscription to the defaults. */
    private val tabSettings: Flow<Pair<String?, Boolean>> =
        settings.defaults.map { it.homeZoneId to it.automaticLocalClock }.distinctUntilChanged()

    /**
     * The tab's state. Both the instant and the device zone are re-read on
     * **every tick**, which is what makes `TIME_SET` and `TIMEZONE_CHANGED`
     * free: the tab self-heals within one tick and `SystemEventReceiver` needs
     * no new branch (D2). The same read is what brings the automatic local
     * clock (#24) in and out as the device's zone changes under an open tab.
     *
     * The cost of a 200 ms cadence is paid back by the state being stable —
     * the face is truncated to the second and the rows to the minute — so
     * `distinctUntilChanged` collapses five emissions a second into about one
     * (D18).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun state(): Flow<WorldClockUiState.Loaded> =
        combine(worldClocks.worldClocks(), tabSettings, ::Pair)
            .flatMapLatest { (clocks, tab) ->
                val (storedHome, localClock) = tab
                ticker.ticks(WorldClockDefaults.Tick).map { build(clocks, storedHome, localClock) }
            }
            .distinctUntilChanged()

    /**
     * The picker's state for [mode], re-derived when [query] or the stored list
     * changes. `loading` is true until `ZoneDirectory.entries()` lands — the
     * catalog is ~450 ids and three ICU calls each, and it is built the first
     * time a picker opens rather than when the tab does (D4).
     */
    fun pickerState(mode: ZonePickerMode, query: Flow<String>): Flow<ZonePickerUiState> {
        // Read once, at the instant the picker opened: a ticking picker is a
        // ticking picker, and the GMT labels would all move together anyway.
        val openedAt = wallClock.now()
        val deviceZone = zones.current()
        val catalog: Flow<Catalog?> = flow {
            emit(null)
            emit(Catalog(directory.entries(), directory.entryFor(deviceZone.id).city))
        }
        return combine(
            catalog,
            query,
            worldClocks.worldClocks(),
            storedHomeZoneId,
        ) { built, text, clocks, storedHome ->
            ZonePickerUiState(
                mode = mode,
                query = text,
                loading = built == null,
                rows = built?.let {
                    ZonePickerRows.from(
                        mode = mode,
                        entries = it.entries,
                        query = text,
                        now = openedAt,
                        selectedZoneIds = selectedZoneIds(mode, clocks, storedHome, deviceZone),
                        deviceCity = it.deviceCity,
                        // Nothing stored means home follows the device, which is
                        // a selection of its own rather than an absence.
                        deviceZoneSelected = storedHome == null,
                    )
                }.orEmpty(),
            )
        }
    }

    private suspend fun build(
        clocks: List<WorldClock>,
        storedHome: String?,
        localClock: Boolean,
    ): WorldClockUiState.Loaded {
        val now = wallClock.now()
        val deviceZone = zones.current()
        val homeZone = HomeZone.resolve(storedHome, deviceZone)
        val savedZoneIds = clocks.map { it.zoneId }
        val localZone = LocalClock.zoneToShow(
            enabled = localClock,
            homeZone = homeZone,
            deviceZone = deviceZone,
            savedZoneIds = savedZoneIds,
            at = now,
        )
        val zoneIds = (savedZoneIds + homeZone.id + listOfNotNull(localZone?.id)).distinct()
        // Both memos live inside the directory, keyed on the locale it reports:
        // a cache here would survive a per-app language change and keep every
        // city in the old language while the ICU zone name switched. Both are
        // asked in one batch, so a tick costs two dispatches, not two per row.
        val entries = directory.entriesFor(zoneIds)
        val zoneNames = directory.displayNamesOf(zoneIds, now)
        return WorldClockUiState.Loaded(
            home = WorldClockRows.home(homeZone, now, entries, zoneNames),
            rows = WorldClockRows.from(clocks, homeZone, now, entries, zoneNames),
            canAdd = clocks.size < WorldClocks.MAX,
            local = localZone?.let { WorldClockRows.local(it, homeZone, now, entries, zoneNames) },
        )
    }

    private fun selectedZoneIds(
        mode: ZonePickerMode,
        clocks: List<WorldClock>,
        storedHome: String?,
        deviceZone: ZoneId,
    ): Set<String> = when (mode) {
        ZonePickerMode.ADD -> clocks.mapTo(mutableSetOf()) { it.zoneId }
        // Only an explicitly stored home checks a row; following the device
        // checks the device row instead.
        ZonePickerMode.HOME ->
            storedHome?.let { setOf(HomeZone.resolve(it, deviceZone).id) }.orEmpty()
    }
}
