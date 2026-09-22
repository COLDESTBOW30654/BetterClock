package de.jeanlucmakiola.clockula.data.zones

import kotlin.time.Instant

/**
 * The ICU seam. Every method is **total and never throws**: ICU on an unusual
 * OEM build must degrade a caption, not crash a tab.
 */
interface ZoneNames {
    /** The locale ICU is currently resolving names in, as a language tag. */
    fun localeTag(): String

    /** The tzdata's canonical id for [zoneId]; [zoneId] itself when ICU cannot say. */
    fun canonicalId(zoneId: String): String

    /** ICU's localised exemplar city for [zoneId]; null when ICU has none. */
    fun cityOf(zoneId: String): String?

    /** The localised country name for [zoneId]'s region; null when unknown or worldwide. */
    fun countryOf(zoneId: String): String?

    /** ICU's long display name at [at]; null when ICU has none. */
    fun displayNameOf(zoneId: String, at: Instant): String?
}
