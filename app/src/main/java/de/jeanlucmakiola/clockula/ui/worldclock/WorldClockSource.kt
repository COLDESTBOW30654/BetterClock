package de.jeanlucmakiola.clockula.ui.worldclock

import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.zones.ZoneDirectory
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.time.ClockChanges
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
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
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
    private val clockChanges: ClockChanges,
) {
    /** What the picker needs before it can draw a row; null while it is still being built. */
    private data class Catalog(val entries: List<ZoneEntry>, val deviceCity: String)

    /** The two settings the tab reads: the stored home zone and the local-clock switch. */
    private val tabSettings: Flow<Pair<String?, Boolean>> =
        settings.defaults.map { it.homeZoneId to it.automaticLocalClock }.distinctUntilChanged()

    private val storedHomeZoneId: Flow<String?> =
        tabSettings.map { it.first }.distinctUntilChanged()

    /**
     * The tab's state. Both the instant and the device zone are re-read on
     * **every tick**. [ClockChanges] restarts the tick, so `TIME_SET` and
     * `TIMEZONE_CHANGED` show at once rather than at the next minute, and the
     * restarted ticker measures its next wait against the clock as it now
     * reads. It sits outside the `flatMapLatest`, so its receiver is
     * registered once per subscription rather than once per list edit, and
     * `onStart` lets the first state through without waiting for a broadcast.
     * `SystemEventReceiver` still needs no new branch (D2).
     * The same read is what brings the automatic local clock (#24) in and out
     * as the device's zone changes under an open tab.
     *
     * [refreshes] does the same for what no broadcast announces: the screen
     * sends one on every resume, which covers a per-app language change (the
     * activity is recreated, the ViewModel and this flow are not) and a
     * `delay` stretched by a deep sleep (the main looper's clock stops while
     * the device sleeps) without waiting for the next minute.
     *
     * The tick is aligned to the wall clock and only as fine as the readouts:
     * once a minute, or once a second when the user turned seconds on (#23).
     * Everything shown is truncated to that same unit, so each tick is one new
     * state and `distinctUntilChanged` only drops the odd early wake (D18).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun state(refreshes: Flow<Unit>): Flow<WorldClockUiState.Loaded> =
        combine(
            worldClocks.worldClocks(),
            tabSettings,
            settings.worldClockSeconds,
            merge(clockChanges.changes(), refreshes).onStart { emit(Unit) },
        ) { clocks, tab, seconds, _ -> Triple(clocks, tab, seconds) }
            .flatMapLatest { (clocks, tab, seconds) ->
                val (storedHome, localClock) = tab
                ticker.alignedTicks(WorldClockDefaults.tickFor(seconds))
                    .map { build(clocks, storedHome, localClock, seconds) }
            }
            // Outside the tick: how home is drawn changes nothing it computes,
            // so flipping it neither restarts the ticker nor waits for it.
            .combine(settings.compactHomeClock) { loaded, compact -> loaded.copy(compactHome = compact) }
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
        showSeconds: Boolean,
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
            home = WorldClockRows.home(homeZone, now, entries, zoneNames, showSeconds),
            rows = WorldClockRows.from(clocks, homeZone, now, entries, zoneNames, showSeconds),
            canAdd = clocks.size < WorldClocks.MAX,
            showSeconds = showSeconds,
            local = localZone?.let { WorldClockRows.local(it, homeZone, now, entries, zoneNames, showSeconds) },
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
