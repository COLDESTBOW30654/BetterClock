package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.zones.ZoneNames
import kotlin.time.Instant

/**
 * A [ZoneNames] a test writes by hand, counts calls on, and can make throw.
 * The counters are what makes "the catalog is built once" assertable; the
 * [failEverything] flag is what makes "the directory never propagates an ICU
 * failure" assertable (M8 D23).
 */
class FakeZoneNames(
    var localeTag: String = "en",
    var canonical: Map<String, String> = emptyMap(),
    var cities: Map<String, String> = emptyMap(),
    var countries: Map<String, String> = emptyMap(),
    var displayNames: Map<String, String> = emptyMap(),
) : ZoneNames {

    var failEverything: Boolean = false

    var canonicalCalls: Int = 0
        private set

    var cityCalls: Int = 0
        private set

    var countryCalls: Int = 0
        private set

    var displayNameCalls: Int = 0
        private set

    override fun localeTag(): String {
        failIfAsked()
        return localeTag
    }

    override fun canonicalId(zoneId: String): String {
        canonicalCalls++
        failIfAsked()
        return canonical[zoneId] ?: zoneId
    }

    override fun cityOf(zoneId: String): String? {
        cityCalls++
        failIfAsked()
        return cities[zoneId]
    }

    override fun countryOf(zoneId: String): String? {
        countryCalls++
        failIfAsked()
        return countries[zoneId]
    }

    override fun displayNameOf(zoneId: String, at: Instant): String? {
        displayNameCalls++
        failIfAsked()
        return displayNames[zoneId]
    }

    fun resetCounts() {
        canonicalCalls = 0
        cityCalls = 0
        countryCalls = 0
        displayNameCalls = 0
    }

    private fun failIfAsked() {
        if (failEverything) error("ICU is unavailable on this build")
    }
}
