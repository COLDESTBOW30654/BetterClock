package de.jeanlucmakiola.clockula.data.zones

import android.icu.text.TimeZoneNames
import android.icu.util.ULocale
import java.util.Date
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only file in the app that may name `android.icu` — a build rule pins it
 * (`ArchitectureRulesTest`). Every call is guarded, so an OEM build with a
 * broken or trimmed ICU degrades a caption rather than taking the tab down.
 *
 * Deliberately not unit-tested: `android.icu` does not exist on the JVM test
 * classpath, and everything above it is asserted over `FakeZoneNames`.
 */
@Singleton
class IcuZoneNames @Inject constructor() : ZoneNames {

    /** ICU's own "worldwide" region — not a country anybody would recognise. */
    private val worldwide = "001"

    override fun localeTag(): String = guarded { ULocale.getDefault().toLanguageTag() }.orEmpty()

    override fun canonicalId(zoneId: String): String =
        guarded { android.icu.util.TimeZone.getCanonicalID(zoneId) } ?: zoneId

    override fun cityOf(zoneId: String): String? = guarded {
        TimeZoneNames.getInstance(ULocale.getDefault()).getExemplarLocationName(zoneId)
    }

    override fun countryOf(zoneId: String): String? = guarded {
        val region = android.icu.util.TimeZone.getRegion(zoneId)
        if (region == null || region == worldwide) {
            null
        } else {
            ULocale("und-$region").getDisplayCountry(ULocale.getDefault())
        }
    }

    /**
     * The metazone recipe: a zone's long name is its metazone's name in the
     * phase it is actually in ("Central European Summer Time"), falling back to
     * the generic name when ICU has no metazone for it.
     */
    override fun displayNameOf(zoneId: String, at: Instant): String? = guarded {
        val locale = ULocale.getDefault()
        val zone = android.icu.util.TimeZone.getTimeZone(zoneId)
        val millis = at.toEpochMilliseconds()
        val daylight = zone.inDaylightTime(Date(millis))
        val names = TimeZoneNames.getInstance(locale)
        val metaZoneId = names.getMetaZoneID(zoneId, millis)
        val style = if (daylight) {
            TimeZoneNames.NameType.LONG_DAYLIGHT
        } else {
            TimeZoneNames.NameType.LONG_STANDARD
        }
        metaZoneId
            ?.let { names.getMetaZoneDisplayName(it, style) }
            ?.takeIf { it.isNotBlank() }
            ?: zone.getDisplayName(daylight, android.icu.util.TimeZone.LONG_GENERIC, locale)
    }

    private fun guarded(call: () -> String?): String? =
        runCatching(call).getOrNull()?.takeIf { it.isNotBlank() }
}
