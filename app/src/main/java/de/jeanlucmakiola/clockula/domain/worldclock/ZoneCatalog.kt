package de.jeanlucmakiola.clockula.domain.worldclock

/** One pickable zone, as the picker and the rows both see it. */
data class ZoneEntry(
    val zoneId: String,
    /** ICU's exemplar city, or [ZoneCatalog.cityFallbackFor] when ICU has none. */
    val city: String,
    /** The localised country name, or null when ICU has none. */
    val country: String? = null,
)

object ZoneCatalog {

    /** The ten IANA region prefixes a user-facing zone id may carry. */
    val REGIONS: Set<String> = setOf(
        "Africa",
        "America",
        "Antarctica",
        "Arctic",
        "Asia",
        "Atlantic",
        "Australia",
        "Europe",
        "Indian",
        "Pacific",
    )

    /** Kept unconditionally when the device knows it: no region prefix, and ICU canonicalises it to `Etc/UTC`. */
    const val UTC: String = "UTC"

    /**
     * The pickable ids: region-based ids that are their own canonical id, plus
     * [UTC]. Sorted ascending by id. Pure — [canonicalOf] is the only thing
     * that needs ICU, and it must be total (identity when ICU cannot say).
     *
     * The region rule drops `Etc/GMT+5`, `US/Pacific` and `EST5EDT`: a fixed
     * offset is not a place, and it will be wrong in six months. The canonical
     * rule drops the tzdata's own `backward` aliases, so the picker offers
     * Asia/Kolkata and not also Asia/Calcutta — the answer comes from the
     * device's tzdata rather than from a table of ours that would rot.
     *
     * An alias is only dropped when its canonical id is itself available: ICU
     * (`com.android.i18n`) and tzdata (`com.android.tzdata`) are separately
     * updatable APEX modules and can disagree, and a device whose tzdata still
     * says `Europe/Kiev` while ICU already says `Europe/Kyiv` must not be left
     * with no pickable zone for Ukraine at all.
     */
    fun pickableIds(available: Set<String>, canonicalOf: (String) -> String): List<String> =
        available
            .filter { id ->
                if (id == UTC) return@filter true
                if (!isRegionId(id)) return@filter false
                val canonical = canonicalOf(id)
                canonical == id || canonical !in available
            }
            .sorted()

    /**
     * The last `/`-segment with underscores replaced by spaces, trimmed; the
     * input trimmed when that is blank. Never throws.
     */
    fun cityFallbackFor(zoneId: String): String {
        val segment = zoneId.substringAfterLast('/').replace('_', ' ').trim()
        return segment.ifBlank { zoneId.trim() }
    }

    /** By `ZoneSearch.fold(city)` ascending, then [ZoneEntry.zoneId] ascending. */
    fun sorted(entries: List<ZoneEntry>): List<ZoneEntry> =
        entries.sortedWith(compareBy({ ZoneSearch.fold(it.city) }, { it.zoneId }))

    /**
     * True when [cityFallbackFor] gives a fair name for [zoneId]: a place id,
     * current (`Asia/Tokyo`) or legacy (`US/Pacific`), or [UTC]. False for the
     * `Etc/` offsets and the bare abbreviations tzdata also lists (`Etc/GMT-9`,
     * `CET`), whose last segment is no place and, for `Etc/GMT±n`, has the sign
     * reversed.
     */
    fun hasPlaceName(zoneId: String): Boolean =
        zoneId == UTC || ('/' in zoneId && !zoneId.startsWith("Etc/"))

    private fun isRegionId(zoneId: String): Boolean =
        zoneId.contains('/') && zoneId.substringBefore('/') in REGIONS
}
