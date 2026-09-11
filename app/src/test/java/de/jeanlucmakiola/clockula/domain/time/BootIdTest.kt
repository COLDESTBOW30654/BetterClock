package de.jeanlucmakiola.clockula.domain.time

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.time.deriveBootId
import de.jeanlucmakiola.clockula.testing.T0
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The gate that decides whether a monotonic anchor written before the last
 * reboot can still be believed. A wrong answer here means a running timer
 * counts down from a dead anchor.
 */
class BootIdTest {

    @Test
    fun `the boot count decides when both sides have one`() {
        val first = BootId(bootCount = 12, approximateBootInstant = T0)

        val same = first.isSameBootAs(BootId(bootCount = 12, approximateBootInstant = T0 + 10.hours))

        assertThat(same).isTrue()
    }

    @Test
    fun `different boot counts are different boots however close the instants are`() {
        val first = BootId(bootCount = 12, approximateBootInstant = T0)

        val same = first.isSameBootAs(BootId(bootCount = 13, approximateBootInstant = T0))

        assertThat(same).isFalse()
    }

    @Test
    fun `without boot counts, instants inside the tolerance are the same boot`() {
        val first = BootId(bootCount = null, approximateBootInstant = T0)

        val same = first.isSameBootAs(BootId(bootCount = null, approximateBootInstant = T0 + 30.seconds))

        assertThat(same).isTrue()
    }

    @Test
    fun `without boot counts, instants beyond the tolerance are different boots`() {
        val first = BootId(bootCount = null, approximateBootInstant = T0)

        val same = first.isSameBootAs(BootId(bootCount = null, approximateBootInstant = T0 + 5.minutes))

        assertThat(same).isFalse()
    }

    @Test
    fun `one missing boot count falls back to comparing the derived instants`() {
        val counted = BootId(bootCount = 12, approximateBootInstant = T0)

        assertThat(counted.isSameBootAs(BootId(null, T0 + 30.seconds))).isTrue()
        assertThat(counted.isSameBootAs(BootId(null, T0 + 5.minutes))).isFalse()
    }

    @Test
    fun `an id with a boot count round-trips through encode and decode`() {
        val id = BootId(bootCount = 12, approximateBootInstant = T0)

        assertThat(BootId.decode(id.encode())).isEqualTo(id)
    }

    @Test
    fun `an id without a boot count round-trips through encode and decode`() {
        val id = BootId(bootCount = null, approximateBootInstant = T0)

        assertThat(BootId.decode(id.encode())).isEqualTo(id)
    }

    @Test
    fun `anything malformed decodes as no known previous boot`() {
        val decoded = listOf(null, "", "   ", "garbage", "1", "1|2|3", "x|y").map(BootId::decode)

        assertThat(decoded.filterNotNull()).isEmpty()
    }

    @Test
    fun `the derived id subtracts uptime from the wall clock and reads zero as absent`() {
        assertThat(deriveBootId(bootCount = 7, wallClock = T0, elapsedRealtime = 2.hours))
            .isEqualTo(BootId(bootCount = 7, approximateBootInstant = T0 - 2.hours))
        assertThat(deriveBootId(bootCount = null, wallClock = T0, elapsedRealtime = 2.hours))
            .isEqualTo(BootId(bootCount = null, approximateBootInstant = T0 - 2.hours))
        assertThat(deriveBootId(bootCount = 0, wallClock = T0, elapsedRealtime = 2.hours).bootCount)
            .isNull()
    }
}
