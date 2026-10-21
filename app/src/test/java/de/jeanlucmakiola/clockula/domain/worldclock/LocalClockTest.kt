package de.jeanlucmakiola.clockula.domain.worldclock

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.instantAt
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.time.Instant

/**
 * #24 — when the device's own zone is shown as a temporary row. "Different"
 * is a different UTC offset at the instant, as Google Clock decides it.
 */
class LocalClockTest {

    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")
    private val paris: ZoneId = ZoneId.of("Europe/Paris")
    private val london: ZoneId = ZoneId.of("Europe/London")
    private val july: Instant = instantAt(BERLIN, "2026-07-01T12:00")

    private fun show(
        storedHome: String?,
        device: ZoneId,
        saved: List<String> = emptyList(),
        enabled: Boolean = true,
        at: Instant = july,
    ): ZoneId? = LocalClock.zoneToShow(enabled, HomeZone.resolve(storedHome, device), device, saved, at)

    @Test
    fun `a device away from a stored home is shown`() {
        assertThat(show(storedHome = "Europe/Berlin", device = tokyo)).isEqualTo(tokyo)
    }

    @Test
    fun `home that follows the device can never differ from it`() {
        assertThat(show(storedHome = null, device = tokyo)).isNull()
    }

    @Test
    fun `a device at home is not shown`() {
        assertThat(show(storedHome = "Europe/Berlin", device = BERLIN)).isNull()
    }

    @Test
    fun `another zone on home's offset is not a different time`() {
        assertThat(show(storedHome = "Europe/Berlin", device = paris)).isNull()
    }

    @Test
    fun `the offset is the one at the instant, so DST counts`() {
        // London is an hour behind Berlin all year, but Lisbon and London agree
        // in summer and in winter: the rule is the offset now, not the zone id.
        assertThat(show(storedHome = "Europe/Lisbon", device = london)).isNull()
        assertThat(show(storedHome = "Europe/Berlin", device = london)).isEqualTo(london)
    }

    @Test
    fun `a DST change on one side alone can bring it in`() {
        // Phoenix keeps MST; Denver is on it only in winter.
        val phoenix = ZoneId.of("America/Phoenix")
        val january = instantAt(BERLIN, "2026-01-15T12:00")
        assertThat(show(storedHome = "America/Denver", device = phoenix, at = january)).isNull()
        assertThat(show(storedHome = "America/Denver", device = phoenix, at = july)).isEqualTo(phoenix)
    }

    @Test
    fun `switched off, it is never shown`() {
        assertThat(show(storedHome = "Europe/Berlin", device = tokyo, enabled = false)).isNull()
    }

    @Test
    fun `a saved city on the device's offset already shows the local time`() {
        assertThat(show(storedHome = "Europe/Berlin", device = tokyo, saved = listOf("Asia/Seoul"))).isNull()
        assertThat(show(storedHome = "Europe/Berlin", device = tokyo, saved = listOf("Asia/Tokyo"))).isNull()
    }

    @Test
    fun `a saved city on another offset does not hide it`() {
        assertThat(show(storedHome = "Europe/Berlin", device = tokyo, saved = listOf("America/New_York")))
            .isEqualTo(tokyo)
    }

    @Test
    fun `a saved zone the device no longer knows is skipped, not thrown on`() {
        assertThat(show(storedHome = "Europe/Berlin", device = tokyo, saved = listOf("Mars/Olympus")))
            .isEqualTo(tokyo)
    }

    @Test
    fun `a stored home the device dropped falls back to the device, so nothing differs`() {
        assertThat(show(storedHome = "Mars/Olympus", device = tokyo)).isNull()
    }

    @Test
    fun `a device on a bare offset has no city to show`() {
        assertThat(show(storedHome = "Europe/Berlin", device = ZoneOffset.ofHours(9))).isNull()
    }
}
