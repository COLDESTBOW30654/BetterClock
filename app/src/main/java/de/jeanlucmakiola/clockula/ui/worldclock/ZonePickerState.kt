package de.jeanlucmakiola.clockula.ui.worldclock

import de.jeanlucmakiola.clockula.domain.worldclock.ZoneComparisons
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneEntry
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneOffsetFormat
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneSearch
import java.time.ZoneId
import kotlin.time.Instant

internal enum class ZonePickerMode { ADD, HOME }

internal sealed interface ZonePickerRow {
    /** Only in [ZonePickerMode.HOME], only while the query is blank, always first. */
    data class DeviceZone(val city: String, val selected: Boolean) : ZonePickerRow

    data class Zone(
        val zoneId: String,
        val city: String,
        /** The localised country, or null — the screen falls back to the zone id. */
        val country: String?,
        /** `"GMT+5:45"`, computed once at the instant the picker opened. */
        val gmt: String,
        /** Already on the tab (ADD), or the current home (HOME). */
        val selected: Boolean,
    ) : ZonePickerRow
}

internal data class ZonePickerUiState(
    val mode: ZonePickerMode,
    val query: String,
    /** True until the directory's first build lands. */
    val loading: Boolean,
    val rows: List<ZonePickerRow>,
)

internal object ZonePickerRows {
    /**
     * Pure; never throws. An entry whose zone id `ZoneId` cannot parse is
     * dropped — a picker row nobody can pick is worse than one fewer row.
     *
     * The device-zone row belongs to [ZonePickerMode.HOME] alone, and only
     * while the query is blank: a row that survives a search for "tokyo" is
     * noise.
     */
    fun from(
        mode: ZonePickerMode,
        entries: List<ZoneEntry>,
        query: String,
        now: Instant,
        selectedZoneIds: Set<String>,
        deviceCity: String,
        deviceZoneSelected: Boolean,
    ): List<ZonePickerRow> {
        val zones = ZoneSearch.filter(entries, query)
            .distinctBy { it.zoneId }
            .mapNotNull { entry ->
                val zone = runCatching { ZoneId.of(entry.zoneId) }.getOrNull() ?: return@mapNotNull null
                ZonePickerRow.Zone(
                    zoneId = entry.zoneId,
                    city = entry.city,
                    country = entry.country,
                    gmt = ZoneOffsetFormat.gmtLabel(ZoneComparisons.utcOffsetMinutes(zone, now)),
                    selected = entry.zoneId in selectedZoneIds,
                )
            }
        val deviceRow = ZonePickerRow.DeviceZone(city = deviceCity, selected = deviceZoneSelected)
            .takeIf { mode == ZonePickerMode.HOME && query.isBlank() }
        return listOfNotNull(deviceRow) + zones
    }
}
