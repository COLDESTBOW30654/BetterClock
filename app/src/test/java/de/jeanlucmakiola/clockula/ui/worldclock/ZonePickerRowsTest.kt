package de.jeanlucmakiola.clockula.ui.worldclock

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneEntry
import de.jeanlucmakiola.clockula.testing.T0
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * §5.8 — 15 cases. One picker, two modes (D16): the device-zone row belongs to
 * HOME and only while the query is blank, the check follows the mode, and the
 * GMT label is read once at the instant the picker opened (D15).
 */
class ZonePickerRowsTest {

    private val berlin = ZoneEntry("Europe/Berlin", "Berlin", "Germany")
    private val newYork = ZoneEntry("America/New_York", "New York", "United States")
    private val tokyo = ZoneEntry("Asia/Tokyo", "Tokyo", "Japan")
    private val kolkata = ZoneEntry("Asia/Kolkata", "Kolkata", "India")
    private val utc = ZoneEntry("UTC", "UTC", null)

    private val entries = listOf(berlin, newYork, tokyo)

    /** 2024-07-15T12:00:00Z — Berlin on summer time. */
    private val july: Instant = Instant.fromEpochMilliseconds(1_721_044_800_000L)

    private fun rows(
        mode: ZonePickerMode = ZonePickerMode.ADD,
        entries: List<ZoneEntry> = this.entries,
        query: String = "",
        now: Instant = T0,
        selectedZoneIds: Set<String> = emptySet(),
        deviceCity: String = "Berlin",
        deviceZoneSelected: Boolean = false,
    ) = ZonePickerRows.from(
        mode = mode,
        entries = entries,
        query = query,
        now = now,
        selectedZoneIds = selectedZoneIds,
        deviceCity = deviceCity,
        deviceZoneSelected = deviceZoneSelected,
    )

    private fun List<ZonePickerRow>.zones(): List<ZonePickerRow.Zone> =
        filterIsInstance<ZonePickerRow.Zone>()

    private fun List<ZonePickerRow>.deviceZone(): ZonePickerRow.DeviceZone? =
        filterIsInstance<ZonePickerRow.DeviceZone>().singleOrNull()

    /** §5.8 #1 */
    @Test
    fun `adding a city offers the cities and nothing else`() {
        val built = rows(mode = ZonePickerMode.ADD)

        assertThat(built.zones().map { it.zoneId })
            .containsExactly(berlin.zoneId, newYork.zoneId, tokyo.zoneId).inOrder()
        assertThat(built.deviceZone()).isNull()
    }

    /** §5.8 #2 */
    @Test
    fun `choosing a home zone offers the device's own first`() {
        val built = rows(mode = ZonePickerMode.HOME)

        assertThat(built.first()).isInstanceOf(ZonePickerRow.DeviceZone::class.java)
        assertThat(built.zones()).hasSize(3)
    }

    /** §5.8 #3 */
    @Test
    fun `a search hides the device-zone row`() {
        val built = rows(mode = ZonePickerMode.HOME, query = "tokyo")

        assertThat(built.deviceZone()).isNull()
    }

    /** §5.8 #4 */
    @Test
    fun `whitespace is a blank query, so the device-zone row stays`() {
        val built = rows(mode = ZonePickerMode.HOME, query = "   ")

        assertThat(built.deviceZone()).isNotNull()
    }

    /** §5.8 #5 */
    @Test
    fun `following the device is a selection of its own`() {
        val built = rows(mode = ZonePickerMode.HOME, deviceZoneSelected = true)

        assertThat(built.deviceZone()?.selected).isTrue()
        assertThat(built.zones().filter { it.selected }).isEmpty()
    }

    /** §5.8 #6 */
    @Test
    fun `a zone already on the tab carries the check`() {
        val built = rows(mode = ZonePickerMode.ADD, selectedZoneIds = setOf(berlin.zoneId))

        assertThat(built.zones().filter { it.selected }.map { it.zoneId })
            .containsExactly(berlin.zoneId)
    }

    /** §5.8 #7 */
    @Test
    fun `the stored home zone carries the check instead of the device row`() {
        val built = rows(
            mode = ZonePickerMode.HOME,
            selectedZoneIds = setOf(tokyo.zoneId),
            deviceZoneSelected = false,
        )

        assertThat(built.zones().filter { it.selected }.map { it.zoneId })
            .containsExactly(tokyo.zoneId)
        assertThat(built.deviceZone()?.selected).isFalse()
    }

    /** §5.8 #8 */
    @Test
    fun `the query filters the rows through the catalog's own search`() {
        val built = rows(query = "york")

        assertThat(built.zones().map { it.zoneId }).containsExactly(newYork.zoneId)
    }

    /** §5.8 #9 */
    @Test
    fun `a query matching nothing yields no rows at all`() {
        val built = rows(query = "zzz")

        assertThat(built).isEmpty()
    }

    /** §5.8 #10 */
    @Test
    fun `each row carries its GMT label`() {
        val built = rows(entries = listOf(berlin, kolkata, utc)).zones().associateBy { it.zoneId }

        assertThat(built.getValue(berlin.zoneId).gmt).isEqualTo("GMT+1")
        assertThat(built.getValue(kolkata.zoneId).gmt).isEqualTo("GMT+5:30")
        assertThat(built.getValue(utc.zoneId).gmt).isEqualTo("GMT")
    }

    /** §5.8 #11 */
    @Test
    fun `the GMT label is read at the instant the picker opened`() {
        val built = rows(entries = listOf(berlin), now = july).zones().single()

        assertThat(built.gmt).isEqualTo("GMT+2")
    }

    /** §5.8 #12 */
    @Test
    fun `an entry no ZoneId can parse is dropped rather than thrown on`() {
        val built = rows(entries = listOf(berlin, ZoneEntry("Mars/Olympus", "Olympus", null)))

        assertThat(built.zones().map { it.zoneId }).containsExactly(berlin.zoneId)
    }

    /** §5.8 #13 */
    @Test
    fun `the device-zone row is summarised with the device's current city`() {
        val built = rows(mode = ZonePickerMode.HOME, deviceCity = "Berlin")

        assertThat(built.deviceZone()?.city).isEqualTo("Berlin")
    }

    /** §5.8 #14 */
    @Test
    fun `a duplicated entry yields one row`() {
        val built = rows(entries = listOf(berlin, berlin, newYork))

        assertThat(built.zones().map { it.zoneId })
            .containsExactly(berlin.zoneId, newYork.zoneId)
    }

    /** §5.8 #15 */
    @Test
    fun `a missing country stays missing, for the screen to decide`() {
        val built = rows(entries = listOf(utc)).zones().single()

        assertThat(built.country).isNull()
    }
}
