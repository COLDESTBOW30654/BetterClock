package de.jeanlucmakiola.clockula.data.zones

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneCatalog
import de.jeanlucmakiola.clockula.testing.FakeZoneNames
import de.jeanlucmakiola.clockula.testing.FakeZoneProvider
import de.jeanlucmakiola.clockula.testing.T0
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * §5.6 — 14 cases. The catalog is built once per locale behind one `Mutex`
 * (D4), the display name is memoised on the DST phase so a tab open across a
 * transition picks the new name up, and an ICU failure degrades a caption
 * rather than crashing a tab (D3).
 */
class ZoneDirectoryTest {

    private val berlin = "Europe/Berlin"
    private val saoPaulo = "America/Sao_Paulo"
    private val zurich = "Europe/Zurich"

    /** 2023-07-15T12:00:00Z — Berlin on summer time. */
    private val summer: Instant = Instant.fromEpochMilliseconds(1_689_422_400_000L)

    /** 2023-11-14T22:13:20Z — Berlin back on standard time. */
    private val winter: Instant = T0

    private fun names() = FakeZoneNames(
        cities = mapOf(berlin to "Berlin", saoPaulo to "São Paulo", zurich to "Zürich"),
        countries = mapOf(berlin to "Germany", saoPaulo to "Brazil", zurich to "Switzerland"),
    )

    private fun zones(vararg ids: String) =
        FakeZoneProvider(availableIds = ids.toSet())

    private fun directory(
        names: FakeZoneNames,
        zones: FakeZoneProvider,
        dispatcher: TestDispatcher,
    ) = ZoneDirectory(names, zones, dispatcher)

    /** §5.6 #1 */
    @Test
    fun `every pickable id comes back named by ICU`() = runTest {
        val names = names()
        val directory =
            directory(names, zones(berlin, saoPaulo, zurich), UnconfinedTestDispatcher(testScheduler))

        val entries = directory.entries()

        assertThat(entries.map { it.zoneId })
            .containsExactly(berlin, saoPaulo, zurich)
        assertThat(entries.first { it.zoneId == berlin }.city).isEqualTo("Berlin")
    }

    /** §5.6 #2 */
    @Test
    fun `an id ICU cannot name falls back to its last segment and no country`() = runTest {
        val names = FakeZoneNames()
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))

        val entries = directory.entries()

        assertThat(entries.single().city).isEqualTo(ZoneCatalog.cityFallbackFor(berlin))
        assertThat(entries.single().country).isNull()
    }

    /** §5.6 #3 */
    @Test
    fun `the catalog comes back city-sorted`() = runTest {
        val directory =
            directory(names(), zones(zurich, saoPaulo, berlin), UnconfinedTestDispatcher(testScheduler))

        val entries = directory.entries()

        assertThat(entries.map { it.city })
            .containsExactly("Berlin", "São Paulo", "Zürich").inOrder()
    }

    /** §5.6 #4 */
    @Test
    fun `the catalog is built once, not once per caller`() = runTest {
        val names = names()
        val directory =
            directory(names, zones(berlin, saoPaulo, zurich), UnconfinedTestDispatcher(testScheduler))
        directory.entries()
        val afterFirst = names.cityCalls

        directory.entries()

        assertThat(names.cityCalls).isEqualTo(afterFirst)
    }

    /** §5.6 #5 */
    @Test
    fun `a language change rebuilds the catalog in the new language`() = runTest {
        val names = names()
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))
        directory.entries()
        val afterFirst = names.cityCalls

        names.localeTag = "de"
        names.cities = mapOf(berlin to "Berlin (de)")
        val entries = directory.entries()

        assertThat(names.cityCalls).isGreaterThan(afterFirst)
        assertThat(entries.single().city).isEqualTo("Berlin (de)")
    }

    /** §5.6 #6 */
    @Test
    fun `two collectors opening the picker at once build the catalog once`() = runTest {
        val soloNames = names()
        directory(soloNames, zones(berlin, saoPaulo, zurich), UnconfinedTestDispatcher(testScheduler))
            .entries()
        val names = names()
        val directory =
            directory(names, zones(berlin, saoPaulo, zurich), UnconfinedTestDispatcher(testScheduler))

        val first = async { directory.entries() }
        val second = async { directory.entries() }
        first.await()
        second.await()

        assertThat(names.cityCalls).isEqualTo(soloNames.cityCalls)
    }

    /** §5.6 #7 */
    @Test
    fun `an alias the catalog drops still resolves to an entry`() = runTest {
        val names = FakeZoneNames(cities = mapOf("Asia/Calcutta" to "Kolkata"))
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))

        val entry = directory.entryFor("Asia/Calcutta")

        assertThat(entry.zoneId).isEqualTo("Asia/Calcutta")
        assertThat(entry.city).isEqualTo("Kolkata")
    }

    /** §5.6 #8 */
    @Test
    fun `a zone the device no longer knows still resolves to an entry`() = runTest {
        val directory = directory(names(), zones(berlin), UnconfinedTestDispatcher(testScheduler))

        val entry = directory.entryFor("Mars/Olympus")

        assertThat(entry.city).isEqualTo("Olympus")
        assertThat(entry.country).isNull()
    }

    /** §5.6 #9 */
    @Test
    fun `an ICU that throws on everything degrades the catalog rather than the tab`() = runTest {
        val names = names().apply { failEverything = true }
        val directory =
            directory(names, zones(berlin, saoPaulo), UnconfinedTestDispatcher(testScheduler))

        val entries = directory.entries()

        assertThat(entries.map { it.city })
            .containsExactly(ZoneCatalog.cityFallbackFor(berlin), ZoneCatalog.cityFallbackFor(saoPaulo))
        assertThat(entries.map { it.country }).containsExactly(null, null)
    }

    /** §5.6 #10 */
    @Test
    fun `an ICU that throws yields no display name rather than an error`() = runTest {
        val names = names().apply { failEverything = true }
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))

        val name = directory.displayNameOf(berlin, winter)

        assertThat(name).isNull()
    }

    /** §5.6 #11 */
    @Test
    fun `the display name is asked for once per DST phase`() = runTest {
        val names = names().apply { displayNames = mapOf(berlin to "Central European Standard Time") }
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))

        directory.displayNameOf(berlin, winter)
        directory.displayNameOf(berlin, winter + 1.hours)

        assertThat(names.displayNameCalls).isEqualTo(1)
    }

    /** §5.6 #12 */
    @Test
    fun `a tab open across a transition asks again in the new phase`() = runTest {
        val names = names().apply { displayNames = mapOf(berlin to "Central European Time") }
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))

        directory.displayNameOf(berlin, summer)
        directory.displayNameOf(berlin, winter)

        assertThat(names.displayNameCalls).isEqualTo(2)
    }

    /**
     * §5.6 #13 — the entry memo is keyed on the locale too: a per-app language
     * change must re-resolve the cities the tab shows, not only the catalog the
     * picker shows.
     */
    @Test
    fun `a language change re-resolves an entry in the new language`() = runTest {
        val names = names()
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))
        assertThat(directory.entryFor(berlin).city).isEqualTo("Berlin")

        names.localeTag = "de"
        names.cities = mapOf(berlin to "Berlin (de)")

        assertThat(directory.entryFor(berlin).city).isEqualTo("Berlin (de)")
    }

    /** §5.6 #14 — and in the same language it is asked for once, not once per tick. */
    @Test
    fun `an entry is resolved once per locale, not once per caller`() = runTest {
        val names = names()
        val directory = directory(names, zones(berlin), UnconfinedTestDispatcher(testScheduler))
        directory.entryFor(berlin)
        val afterFirst = names.cityCalls

        directory.entryFor(berlin)
        directory.entriesFor(listOf(berlin, berlin))

        assertThat(names.cityCalls).isEqualTo(afterFirst)
    }
}
