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
    /** True only for region-based IANA ids the device knows; rejects blanks and fixed offsets. */
    fun isValid(zoneId: String): Boolean = zoneId in ZoneId.getAvailableZoneIds()

    /** Trimmed id if [isValid] after trimming, else null. Never throws. */
    fun normalise(zoneId: String?): String? = zoneId?.trim()?.takeIf(::isValid)
}
