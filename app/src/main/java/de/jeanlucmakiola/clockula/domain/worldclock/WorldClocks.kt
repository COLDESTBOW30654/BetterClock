package de.jeanlucmakiola.clockula.domain.worldclock

import de.jeanlucmakiola.clockula.domain.Zones
import java.time.ZoneId
import kotlin.time.Instant

object WorldClocks {
    /**
     * One per hour of the day; the bound a non-lazy reorderable column needs.
     * `ReorderableColumn` composes every row up front at a fixed pitch, so the
     * list needs a ceiling — and twenty-four cities is a list a person can
     * still take in at a glance.
     */
    const val MAX: Int = 24

    /** The order after moving [id] one place earlier. Unchanged when it is first or absent. */
    fun moveUp(idsInOrder: List<Long>, id: Long): List<Long> =
        swapped(idsInOrder, idsInOrder.indexOf(id), -1)

    /** The order after moving [id] one place later. Unchanged when it is last or absent. */
    fun moveDown(idsInOrder: List<Long>, id: Long): List<Long> =
        swapped(idsInOrder, idsInOrder.indexOf(id), +1)

    /** Always a permutation of its input: an out-of-range move is the input itself. */
    private fun swapped(ids: List<Long>, from: Int, by: Int): List<Long> {
        val to = from + by
        if (from < 0 || to !in ids.indices) return ids
        return ids.toMutableList().apply { add(to, removeAt(from)) }
    }
}

object HomeZone {
    /**
     * [storedZoneId] when `Zones.normalise` accepts it, else [deviceZone].
     * Never throws — a blank, an unknown id and a fixed offset all degrade to
     * the device's own zone, because a home the tzdata dropped is not a home.
     */
    fun resolve(storedZoneId: String?, deviceZone: ZoneId): ZoneId =
        Zones.normalise(storedZoneId)
            ?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: deviceZone
}

/**
 * The automatic local clock (#24): the device's own zone as a temporary row
 * while it is somewhere the time differs from home.
 *
 * It is Google Clock's "automatic home clock" turned round. Google's hero is
 * local time and adds home as a row; Clockula's hero face *is* home, so home is
 * already on screen while travelling and the clock that goes missing is the
 * local one.
 */
object LocalClock {

    /**
     * [deviceZone] when the tab should show it as a temporary row, else null.
     *
     * "Different" means a different UTC offset **at [at]**, as Google decides
     * it: Paris while home is Berlin shows no row, and neither does London in
     * winter while home is Lisbon. It is asked again on every tick, so a DST
     * change on either side moves it with the clock.
     *
     * Null when [enabled] is off, when [deviceZone] is not a listed zone id, when no home zone is stored (home then *is*
     * the device's zone, so it can never differ), and when [savedZoneIds]
     * already holds a known zone at the device's offset: that row already
     * shows the local time, and a second one would be a duplicate.
     */
    fun zoneToShow(
        enabled: Boolean,
        storedHomeZoneId: String?,
        deviceZone: ZoneId,
        savedZoneIds: List<String>,
        at: Instant,
    ): ZoneId? {
        // A device zone that is not an id the tzdata lists (a bare offset, say)
        // has no city to name the row after.
        if (!enabled || !Zones.isValid(deviceZone.id)) return null
        val home = HomeZone.resolve(storedHomeZoneId, deviceZone)
        val deviceOffset = ZoneComparisons.utcOffsetMinutes(deviceZone, at)
        if (ZoneComparisons.utcOffsetMinutes(home, at) == deviceOffset) return null
        val alreadyShown = savedZoneIds.any { id ->
            Zones.isValid(id) && ZoneComparisons.utcOffsetMinutes(ZoneId.of(id), at) == deviceOffset
        }
        return deviceZone.takeUnless { alreadyShown }
    }
}
