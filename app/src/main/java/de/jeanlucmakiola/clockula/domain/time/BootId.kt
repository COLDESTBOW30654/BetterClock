package de.jeanlucmakiola.clockula.domain.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Identifies one boot of the device. [bootCount] is authoritative when both
 * sides have it; the derived instant — the wall clock minus the uptime — is the
 * best-effort fallback for a device whose `BOOT_COUNT` is unreadable, and it
 * moves a little under NTP correction, which is what [TOLERANCE] absorbs.
 */
data class BootId(val bootCount: Int?, val approximateBootInstant: Instant) {

    fun isSameBootAs(other: BootId, tolerance: Duration = TOLERANCE): Boolean {
        val count = bootCount
        val otherCount = other.bootCount
        if (count != null && otherCount != null) return count == otherCount

        val drift = approximateBootInstant - other.approximateBootInstant
        return (if (drift.isNegative()) -drift else drift) <= tolerance
    }

    /** `"<count>|<epochMillis>"`, with an empty count field when absent. */
    fun encode(): String = "${bootCount ?: ""}|${approximateBootInstant.toEpochMilliseconds()}"

    companion object {
        val TOLERANCE: Duration = 1.minutes

        /**
         * Strict: blank, malformed or wrong-arity input returns null — which
         * reads as "no known previous boot", i.e. "repair". Guessing here would
         * mean leaving a dead anchor in place.
         */
        fun decode(raw: String?): BootId? {
            val parts = raw?.split('|') ?: return null
            if (parts.size != 2) return null
            val millis = parts[1].toLongOrNull() ?: return null
            val count = parts[0].takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: return null }
            return BootId(count, Instant.fromEpochMilliseconds(millis))
        }
    }
}

interface BootIdProvider {
    fun current(): BootId
}
