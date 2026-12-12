package de.jeanlucmakiola.clockula.data.zones

import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneCatalog
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneEntry
import de.jeanlucmakiola.floret.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The locale-keyed zone catalog and the DST-keyed display-name memo — the one
 * place [ZoneNames] is called from.
 *
 * Runs on [io] because ~450 ids times three ICU calls is not main-thread work
 * and ICU dispatches nothing of its own: the second documented
 * `@IoDispatcher` exception after `SystemRingtoneCatalog`. Cached on the
 * locale tag, because AppCompat's per-app language can change under a running
 * activity and a catalog built in the old language would keep showing it. Built
 * **lazily**: the tab resolves one entry per stored clock through [entryFor],
 * and three rows must not cost 450 ICU calls.
 */
@Singleton
class ZoneDirectory @Inject constructor(
    private val names: ZoneNames,
    private val zones: ZoneProvider,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {

    private data class NameKey(val localeTag: String, val zoneId: String, val daylight: Boolean)

    private val catalogLock = Mutex()
    private val entryLock = Mutex()
    private val nameLock = Mutex()

    private var catalogLocaleTag: String? = null
    private var catalog: List<ZoneEntry> = emptyList()

    private var entryLocaleTag: String? = null
    private val entries = mutableMapOf<String, ZoneEntry>()

    private val displayNames = mutableMapOf<NameKey, String?>()

    /**
     * Every pickable zone, city-sorted. Built once per locale under one
     * `Mutex`, so two collectors opening the picker at once build once. Never
     * throws; empty only if the device's tzdata is.
     */
    suspend fun entries(): List<ZoneEntry> = withContext(io) {
        val localeTag = localeTag()
        catalogLock.withLock {
            if (catalogLocaleTag != localeTag) {
                catalog = build()
                catalogLocaleTag = localeTag
            }
            catalog
        }
    }

    /**
     * The entry for [zoneId], whether or not it is pickable — an alias, or a
     * zone the device's tzdata has dropped. Never throws.
     */
    suspend fun entryFor(zoneId: String): ZoneEntry = entriesFor(listOf(zoneId)).getValue(zoneId)

    /**
     * One entry per id in [zoneIds], memoised on the locale tag. The memo lives
     * here rather than in a caller so a per-app language change re-resolves the
     * cities: a cache above this seam would keep showing the old language until
     * the process died. Batched because a per-tick caller must pay one dispatch,
     * not one per row.
     */
    suspend fun entriesFor(zoneIds: List<String>): Map<String, ZoneEntry> = withContext(io) {
        val localeTag = localeTag()
        entryLock.withLock {
            if (entryLocaleTag != localeTag) {
                entries.clear()
                entryLocaleTag = localeTag
            }
            zoneIds.associateWith { id -> entries.getOrPut(id) { entry(id) } }
        }
    }

    /**
     * ICU's long zone name at [at], memoised on `(locale, zoneId, DST phase)`,
     * so a per-tick caller costs a map lookup — and a tab left open across a
     * transition picks "Summer Time" up on the next tick instead of going stale
     * until the process restarts. Null when ICU has none.
     */
    suspend fun displayNameOf(zoneId: String, at: Instant): String? =
        displayNamesOf(listOf(zoneId), at)[zoneId]

    /**
     * One display name per id in [zoneIds], on the same memo. Batched for the
     * same reason [entriesFor] is: the tab asks on every tick (once a second with
     * seconds on), and a dispatch and a lock per row would be twenty-five of each.
     */
    suspend fun displayNamesOf(zoneIds: List<String>, at: Instant): Map<String, String?> =
        withContext(io) {
            val localeTag = localeTag()
            nameLock.withLock {
                zoneIds.associateWith { zoneId ->
                    val key = NameKey(localeTag, zoneId, isDaylight(zoneId, at))
                    if (key !in displayNames) {
                        displayNames[key] = guarded { names.displayNameOf(zoneId, at) }
                    }
                    displayNames[key]
                }
            }
        }

    private fun build(): List<ZoneEntry> {
        val ids = ZoneCatalog.pickableIds(zones.available()) { id ->
            guarded { names.canonicalId(id) } ?: id
        }
        return ZoneCatalog.sorted(ids.map(::entry))
    }

    private fun entry(zoneId: String): ZoneEntry = ZoneEntry(
        zoneId = zoneId,
        city = guarded { names.cityOf(zoneId) } ?: ZoneCatalog.cityFallbackFor(zoneId),
        country = guarded { names.countryOf(zoneId) },
    )

    private fun localeTag(): String = guarded { names.localeTag() }.orEmpty()

    private fun isDaylight(zoneId: String, at: Instant): Boolean =
        runCatching { ZoneId.of(zoneId).rules.isDaylightSavings(at.toJavaInstant()) }
            .getOrDefault(false)

    /**
     * ICU on an unusual OEM build must degrade a caption, not crash a tab — so
     * every call across the seam comes back as a value or as null, and a blank
     * answer reads as no answer at all.
     */
    private fun guarded(call: () -> String?): String? =
        runCatching(call).getOrNull()?.takeIf { it.isNotBlank() }
}
