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
     * input trimmed when that is blank. `Etc/GMT±n` is the exception: it is
     * named by its real offset instead. Never throws.
     */
    fun cityFallbackFor(zoneId: String): String {
        etcOffsetName(zoneId)?.let { return it }
        val segment = zoneId.substringAfterLast('/').replace('_', ' ').trim()
        return segment.ifBlank { zoneId.trim() }
    }

    /**
     * `Etc/GMT-9` is UTC**+**9: POSIX signs these ids the other way round, so
     * their last segment would name the zone with the wrong sign. A device set
     * by UTC offset rather than by city (Android 13+ offers it) reports one, so
     * the face and the local row name it by its real offset ("GMT+9").
     */
    private fun etcOffsetName(zoneId: String): String? {
        val match = ETC_OFFSET.matchEntire(zoneId.trim()) ?: return null
        val hours = match.groupValues[2].toInt()
        val sign = if (match.groupValues[1] == "-") 1 else -1
        return ZoneOffsetFormat.gmtLabel(sign * hours * MINUTES_PER_HOUR)
    }

    private const val MINUTES_PER_HOUR = 60

    private val ETC_OFFSET = Regex("""Etc/GMT([+-])(\d{1,2})""")

    /** By `ZoneSearch.fold(city)` ascending, then [ZoneEntry.zoneId] ascending. */
    fun sorted(entries: List<ZoneEntry>): List<ZoneEntry> =
        entries.sortedWith(compareBy({ ZoneSearch.fold(it.city) }, { it.zoneId }))

    private fun isRegionId(zoneId: String): Boolean =
        zoneId.contains('/') && zoneId.substringBefore('/') in REGIONS
}
