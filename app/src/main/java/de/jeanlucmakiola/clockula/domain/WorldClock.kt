package de.jeanlucmakiola.clockula.domain

import java.time.ZoneId

data class WorldClock(
    val id: Long,
    val zoneId: String,
    val label: String?,
    val sortOrder: Int,
)

/** False for a row whose zone id no longer exists in the device's tzdata. */
val WorldClock.isKnownZone: Boolean get() = Zones.isValid(zoneId)

/** IANA zone-id validation. Shared with M9's intent-extra validation. */
object Zones {

    /**
     * Snapshotted once. `ZoneId.getAvailableZoneIds()` builds a fresh ~600-entry
     * `HashSet` on every call, and the world clock asks per row per 200 ms tick
     * — twenty-four cities would be a hundred and twenty-five throwaway sets a
     * second. The device's tzdata arrives as an APEX module that takes effect
     * at reboot, so the answer cannot change under a running process.
     */
    private val available: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ZoneId.getAvailableZoneIds()
    }

    /** True only for region-based IANA ids the device knows; rejects blanks and fixed offsets. */
    fun isValid(zoneId: String): Boolean = zoneId in available

    /** Trimmed id if [isValid] after trimming, else null. Never throws. */
    fun normalise(zoneId: String?): String? = zoneId?.trim()?.takeIf(::isValid)
}
