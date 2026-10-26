package de.jeanlucmakiola.clockula.domain.worldclock

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Zones
import org.junit.jupiter.api.Test
import java.time.ZoneId

/**
 * §5.1 — 19 cases. The pickable-id filter is the whole of M8's "no bundled city
 * database": the ids come from the device's own tzdata, the aliases are dropped
 * by the tzdata's own canonicalisation, and `UTC` is the one id kept by name
 * (D10).
 */
class ZoneCatalogTest {

    private val mixed: Set<String> = setOf(
        "Europe/Berlin",
        "Asia/Calcutta",
        "Asia/Kolkata",
        "US/Pacific",
        "Etc/GMT+5",
        "EST5EDT",
        "UTC",
    )

    private val canonicalOf: (String) -> String = { id ->
        when (id) {
            "Asia/Calcutta" -> "Asia/Kolkata"
            "UTC" -> "Etc/UTC"
            else -> id
        }
    }

    private val identity: (String) -> String = { it }

    private val deviceIds: Set<String> = ZoneId.getAvailableZoneIds()

    private fun entry(zoneId: String, city: String) = ZoneEntry(zoneId = zoneId, city = city)

    /** §5.1 #1 */
    @Test
    fun `the pickable ids are the canonical region ids and UTC, id-ascending`() {
        val picked = ZoneCatalog.pickableIds(mixed, canonicalOf)

        assertThat(picked).containsExactly("Asia/Kolkata", "Europe/Berlin", "UTC").inOrder()
    }

    /** §5.1 #2 */
    @Test
    fun `an alias is dropped in favour of its canonical id`() {
        val picked = ZoneCatalog.pickableIds(mixed, canonicalOf)

        assertThat(picked).doesNotContain("Asia/Calcutta")
    }

    /** §5.1 #3 */
    @Test
    fun `an id without an IANA region prefix is dropped`() {
        val picked = ZoneCatalog.pickableIds(mixed, canonicalOf)

        assertThat(picked).containsNoneOf("US/Pacific", "Etc/GMT+5", "EST5EDT")
    }

    /** §5.1 #4 */
    @Test
    fun `UTC survives its own canonicalisation to Etc-UTC`() {
        val picked = ZoneCatalog.pickableIds(setOf("UTC", "Europe/Berlin"), canonicalOf)

        assertThat(picked).contains("UTC")
    }

    /** §5.1 #5 */
    @Test
    fun `UTC is not invented when the device does not know it`() {
        val picked = ZoneCatalog.pickableIds(setOf("Europe/Berlin"), identity)

        assertThat(picked).doesNotContain("UTC")
    }

    /** §5.1 #6 */
    @Test
    fun `an empty tzdata yields an empty list rather than throwing`() {
        val picked = ZoneCatalog.pickableIds(emptySet(), identity)

        assertThat(picked).isEmpty()
    }

    /** §5.1 #7 */
    @Test
    fun `the thinly populated regions are regions too`() {
        val ids = setOf("Antarctica/McMurdo", "Arctic/Longyearbyen", "Indian/Maldives")

        val picked = ZoneCatalog.pickableIds(ids, identity)

        assertThat(picked).containsExactlyElementsIn(ids.sorted()).inOrder()
    }

    /** §5.1 #8 */
    @Test
    fun `the real tzdata yields the cities a clock app must be able to show`() {
        val picked = ZoneCatalog.pickableIds(deviceIds, identity)

        assertThat(picked)
            .containsAtLeast("Europe/Berlin", "America/New_York", "Asia/Tokyo", "UTC")
    }

    /** §5.1 #9 */
    @Test
    fun `the real tzdata yields no fixed-offset or legacy id`() {
        val picked = ZoneCatalog.pickableIds(deviceIds, identity)

        val offenders = picked.filter {
            it.startsWith("Etc/") || it.startsWith("SystemV/") || it.startsWith("US/")
        }
        assertThat(offenders).isEmpty()
    }

    /** §5.1 #10 */
    @Test
    fun `every id from the real tzdata is UTC or carries an IANA region prefix`() {
        val picked = ZoneCatalog.pickableIds(deviceIds, identity)

        val offenders = picked.filterNot {
            it == ZoneCatalog.UTC || it.substringBefore('/') in ZoneCatalog.REGIONS
        }
        assertThat(offenders).isEmpty()
    }

    /** §5.1 #11 */
    @Test
    fun `every id from the real tzdata is one the device can resolve`() {
        val picked = ZoneCatalog.pickableIds(deviceIds, identity)

        val offenders = picked.filterNot(Zones::isValid)
        assertThat(offenders).isEmpty()
    }

    /** §5.1 #12 */
    @Test
    fun `the real tzdata yields a strictly ascending list with no duplicate`() {
        val picked = ZoneCatalog.pickableIds(deviceIds, identity)

        assertThat(picked).isInStrictOrder()
    }

    /** §5.1 #13 */
    @Test
    fun `a three-segment id falls back to its last segment`() {
        val city = ZoneCatalog.cityFallbackFor("America/Argentina/Buenos_Aires")

        assertThat(city).isEqualTo("Buenos Aires")
    }

    /** §5.1 #14 */
    @Test
    fun `the fallback city replaces underscores and keeps a bare id whole`() {
        assertThat(ZoneCatalog.cityFallbackFor("Europe/Berlin")).isEqualTo("Berlin")
        assertThat(ZoneCatalog.cityFallbackFor("Asia/Ho_Chi_Minh")).isEqualTo("Ho Chi Minh")
        assertThat(ZoneCatalog.cityFallbackFor("UTC")).isEqualTo("UTC")
    }

    /** §5.1 #15 */
    @Test
    fun `a degenerate id comes back unchanged rather than throwing`() {
        assertThat(ZoneCatalog.cityFallbackFor("")).isEqualTo("")
        assertThat(ZoneCatalog.cityFallbackFor("/")).isEqualTo("/")
    }

    /** §5.1 #16 */
    @Test
    fun `entries sort by the folded city name, not the accented one`() {
        val entries = listOf(
            entry("Europe/Zurich", "Zürich"),
            entry("America/Sao_Paulo", "São Paulo"),
            entry("Europe/Berlin", "Berlin"),
        )

        val sorted = ZoneCatalog.sorted(entries)

        assertThat(sorted.map { it.city }).containsExactly("Berlin", "São Paulo", "Zürich").inOrder()
    }

    /** §5.1 #17 */
    @Test
    fun `two cities with the same name are separated by their zone id`() {
        val entries = listOf(
            entry("B/Springfield", "Springfield"),
            entry("A/Springfield", "Springfield"),
        )

        val sorted = ZoneCatalog.sorted(entries)

        assertThat(sorted.map { it.zoneId })
            .containsExactly("A/Springfield", "B/Springfield").inOrder()
    }

    /**
     * §5.1 #18 — ICU (`com.android.i18n`) and tzdata (`com.android.tzdata`) are
     * separately updatable APEX modules and can disagree. An alias whose
     * canonical id the device does not have must keep its place, or the region
     * loses its only pickable zone.
     */
    @Test
    fun `an alias whose canonical id the device does not have is kept`() {
        val ids = setOf("Europe/Kiev", "Europe/Berlin")
        val renaming: (String) -> String = { id ->
            if (id == "Europe/Kiev") "Europe/Kyiv" else id
        }

        val picked = ZoneCatalog.pickableIds(ids, renaming)

        assertThat(picked).containsExactly("Europe/Berlin", "Europe/Kiev").inOrder()
    }

    /** §5.1 #19 — and it is still dropped once the canonical id really is there. */
    @Test
    fun `an alias whose canonical id the device does have is still dropped`() {
        val ids = setOf("Europe/Kiev", "Europe/Kyiv")
        val renaming: (String) -> String = { id ->
            if (id == "Europe/Kiev") "Europe/Kyiv" else id
        }

        val picked = ZoneCatalog.pickableIds(ids, renaming)

        assertThat(picked).containsExactly("Europe/Kyiv")
    }

    @Test
    fun `an Etc offset id falls back to its real offset, not its reversed sign`() {
        assertThat(ZoneCatalog.cityFallbackFor("Etc/GMT-9")).isEqualTo("GMT+9")
        assertThat(ZoneCatalog.cityFallbackFor("Etc/GMT+5")).isEqualTo("GMT-5")
        assertThat(ZoneCatalog.cityFallbackFor("Etc/GMT+0")).isEqualTo("GMT")
        assertThat(ZoneCatalog.cityFallbackFor("Etc/UTC")).isEqualTo("UTC")
        assertThat(ZoneCatalog.cityFallbackFor("CET")).isEqualTo("CET")
    }
}
