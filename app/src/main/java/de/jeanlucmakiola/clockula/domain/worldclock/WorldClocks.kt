package de.jeanlucmakiola.clockula.domain.worldclock

import de.jeanlucmakiola.clockula.domain.Zones
import java.time.ZoneId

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
