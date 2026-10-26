package de.jeanlucmakiola.clockula.ui.worldclock

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.worldclock.DayLabel
import de.jeanlucmakiola.clockula.domain.worldclock.OffsetLabel
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneEntry
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.UTC_ZONE
import org.junit.jupiter.api.Test
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * §5.7 — 18 cases, and #23's seconds. The tab as pure data: the row's name,
 * its offset and day relative to **home**, the truncation to the unit the tab
 * ticks in (D18), and the row whose zone the device no longer knows (D14).
 */
class WorldClockRowsTest {

    private val newYork = "America/New_York"
    private val kolkata = "Asia/Kolkata"
    private val honolulu = "Pacific/Honolulu"
    private val kiritimati = "Pacific/Kiritimati"
    private val sydney = "Australia/Sydney"
    private val berlin = "Europe/Berlin"

    /** 2024-01-15T12:00:00Z. */
    private val january: Instant = Instant.fromEpochMilliseconds(1_705_320_000_000L)

    /** 2024-07-15T12:00:00Z. */
    private val july: Instant = Instant.fromEpochMilliseconds(1_721_044_800_000L)

    /** 2023-11-14T12:00:00Z — midday in UTC. */
    private val midday: Instant = Instant.fromEpochMilliseconds(1_699_963_200_000L)

    private val entries: Map<String, ZoneEntry> = listOf(
        ZoneEntry(berlin, "Berlin", "Germany"),
        ZoneEntry(newYork, "New York", "United States"),
        ZoneEntry(kolkata, "Kolkata", "India"),
        ZoneEntry(honolulu, "Honolulu", "United States"),
        ZoneEntry(kiritimati, "Kiritimati", "Kiribati"),
        ZoneEntry(sydney, "Sydney", "Australia"),
    ).associateBy { it.zoneId }

    private fun clock(
        id: Long = 1L,
        zoneId: String,
        label: String? = null,
        sortOrder: Int = 0,
    ) = WorldClock(id = id, zoneId = zoneId, label = label, sortOrder = sortOrder)

    private fun rows(
        clocks: List<WorldClock>,
        homeZone: ZoneId = BERLIN,
        now: Instant = T0,
        zoneNames: Map<String, String?> = emptyMap(),
        showSeconds: Boolean = false,
    ) = WorldClockRows.from(clocks, homeZone, now, entries, zoneNames, showSeconds)

    // --- from ---

    /** §5.7 #1 */
    @Test
    fun `an unlabelled row is named by ICU's city`() {
        val row = rows(listOf(clock(zoneId = berlin))).single()

        assertThat(row.name).isEqualTo("Berlin")
    }

    /** §5.7 #2 */
    @Test
    fun `the user's label wins over the ICU city`() {
        val row = rows(listOf(clock(zoneId = berlin, label = "Büro"))).single()

        assertThat(row.name).isEqualTo("Büro")
    }

    /** §5.7 #3 */
    @Test
    fun `a zone with no entry falls back to its last segment`() {
        val row = rows(listOf(clock(zoneId = "Asia/Ho_Chi_Minh"))).single()

        assertThat(row.name).isEqualTo("Ho Chi Minh")
    }

    /** §5.7 #4 */
    @Test
    fun `the rows keep the repository's order`() {
        val clocks = listOf(
            clock(id = 1L, zoneId = newYork, sortOrder = 0),
            clock(id = 2L, zoneId = kolkata, sortOrder = 1),
            clock(id = 3L, zoneId = honolulu, sortOrder = 2),
        )

        val built = rows(clocks)

        assertThat(built.map { it.id }).containsExactly(1L, 2L, 3L).inOrder()
    }

    /** §5.7 #5 */
    @Test
    fun `a western city reads as behind home, on the same day`() {
        val row = rows(listOf(clock(zoneId = newYork))).single()

        assertThat(row.time).isEqualTo(LocalTime.of(17, 13))
        assertThat(row.offset).isEqualTo(OffsetLabel.Behind(6, 0))
        assertThat(row.day).isEqualTo(DayLabel.TODAY)
    }

    /** §5.7 #6 */
    @Test
    fun `an eastern city reads as ahead of home, already tomorrow`() {
        val row = rows(listOf(clock(zoneId = kolkata))).single()

        assertThat(row.time).isEqualTo(LocalTime.of(3, 43))
        assertThat(row.offset).isEqualTo(OffsetLabel.Ahead(4, 30))
        assertThat(row.day).isEqualTo(DayLabel.TOMORROW)
    }

    /** §5.7 #7 */
    @Test
    fun `a city a day behind home reads as yesterday`() {
        val row = rows(listOf(clock(zoneId = honolulu)), homeZone = ZoneId.of(kiritimati)).single()

        assertThat(row.day).isEqualTo(DayLabel.YESTERDAY)
    }

    /** §5.7 #8 */
    @Test
    fun `home's own row reads as the same time, today`() {
        val row = rows(listOf(clock(zoneId = berlin))).single()

        assertThat(row.offset).isEqualTo(OffsetLabel.Same)
        assertThat(row.day).isEqualTo(DayLabel.TODAY)
    }

    /** §5.7 #9 */
    @Test
    fun `a row's time is truncated to the minute, so half the ticks change nothing`() {
        val clocks = listOf(clock(zoneId = newYork))

        val before = rows(clocks, now = T0)
        val after = rows(clocks, now = T0 + 30.seconds)

        assertThat(after).isEqualTo(before)
    }

    /** #23 */
    @Test
    fun `with seconds on a row's time carries the second`() {
        val clocks = listOf(clock(zoneId = newYork))

        val before = rows(clocks, now = T0, showSeconds = true).single()
        val after = rows(clocks, now = T0 + 1.seconds, showSeconds = true).single()

        assertThat(before.time).isEqualTo(LocalTime.of(17, 13, 20))
        assertThat(after.time).isEqualTo(LocalTime.of(17, 13, 21))
    }

    /** #23 */
    @Test
    fun `with seconds on the millisecond is still dropped`() {
        val clocks = listOf(clock(zoneId = newYork))

        val before = rows(clocks, now = T0, showSeconds = true)
        val after = rows(clocks, now = T0 + 999.milliseconds, showSeconds = true)

        assertThat(after).isEqualTo(before)
    }

    /** §5.7 #10 */
    @Test
    fun `the truncation does not freeze the row`() {
        val clocks = listOf(clock(zoneId = newYork))

        val before = rows(clocks, now = T0)
        val after = rows(clocks, now = T0 + 2.minutes)

        assertThat(after).isNotEqualTo(before)
    }

    /** §5.7 #11 */
    @Test
    fun `a zone the device no longer knows is kept, blank and named from its id`() {
        val row = rows(listOf(clock(zoneId = "Mars/Olympus"))).single()

        assertThat(row.known).isFalse()
        assertThat(row.time).isNull()
        assertThat(row.offset).isNull()
        assertThat(row.day).isNull()
        assertThat(row.name).isEqualTo("Olympus")
    }

    /** §5.7 #12 */
    @Test
    fun `a known zone carries all three readings`() {
        val row = rows(listOf(clock(zoneId = newYork))).single()

        assertThat(row.known).isTrue()
        assertThat(row.time).isNotNull()
        assertThat(row.offset).isNotNull()
        assertThat(row.day).isNotNull()
    }

    /** §5.7 #13 */
    @Test
    fun `the long zone name follows the map it is given`() {
        val clocks = listOf(clock(zoneId = newYork))

        val named = rows(clocks, zoneNames = mapOf(newYork to "Eastern Standard Time")).single()
        val unnamed = rows(clocks).single()

        assertThat(named.zoneName).isEqualTo("Eastern Standard Time")
        assertThat(unnamed.zoneName).isNull()
    }

    /** §5.7 #14 */
    @Test
    fun `no clocks is no rows`() {
        assertThat(rows(emptyList())).isEmpty()
    }

    /** §5.7 #15 */
    @Test
    fun `the offset is read at the instant, so both DST seasons are right`() {
        val clocks = listOf(clock(zoneId = sydney))

        val inJanuary = rows(clocks, now = january).single()
        val inJuly = rows(clocks, now = july).single()

        assertThat(inJanuary.offset).isEqualTo(OffsetLabel.Ahead(10, 0))
        assertThat(inJuly.offset).isEqualTo(OffsetLabel.Ahead(8, 0))
    }

    // --- home ---

    /** §5.7 #16 */
    @Test
    fun `the hero face is home, to the minute`() {
        val home = WorldClockRows.home(BERLIN, T0, entries, emptyMap(), showSeconds = false)

        assertThat(home.zoneId).isEqualTo(berlin)
        assertThat(home.city).isEqualTo("Berlin")
        assertThat(home.time).isEqualTo(LocalTime.of(23, 13))
    }

    /** #23 */
    @Test
    fun `with seconds on the hero face is home to the second`() {
        val home = WorldClockRows.home(BERLIN, T0 + 400.milliseconds, entries, emptyMap(), showSeconds = true)

        assertThat(home.time).isEqualTo(LocalTime.of(23, 13, 20))
    }

    /** §5.7 #17 */
    @Test
    fun `a home zone with no entry falls back to its last segment`() {
        val home = WorldClockRows.home(ZoneId.of("Asia/Ho_Chi_Minh"), T0, entries, emptyMap(), showSeconds = false)

        assertThat(home.city).isEqualTo("Ho Chi Minh")
        assertThat(home.zoneName).isNull()
    }

    /** §5.7 #18 */
    @Test
    fun `the dial's morph carries whether it is the middle of the night there`() {
        val night = WorldClockRows.home(BERLIN, T0, entries, emptyMap(), showSeconds = false)
        val day = WorldClockRows.home(UTC_ZONE, midday, entries, emptyMap(), showSeconds = false)

        assertThat(night.dayFraction).isWithin(0.001f).of(0f)
        assertThat(day.dayFraction).isWithin(0.001f).of(1f)
    }

    // --- local (#24) ---

    @Test
    fun `the local row is the device's zone, read against home, never stored`() {
        val local = WorldClockRows.local(ZoneId.of(newYork), BERLIN, january, entries, emptyMap(), showSeconds = false)

        assertThat(local.id).isEqualTo(WorldClockRows.LOCAL_ROW_ID)
        assertThat(local.name).isEqualTo("New York")
        assertThat(local.offset).isEqualTo(OffsetLabel.Behind(6, 0))
        assertThat(local.time).isEqualTo(LocalTime.of(7, 0))
        assertThat(local.known).isTrue()
    }

    @Test
    fun `a device set by UTC offset names the local row by its real offset`() {
        // Etc/GMT-9 is UTC+9: the id's sign is reversed, so its last segment is no name.
        val local = WorldClockRows.local(ZoneId.of("Etc/GMT-9"), BERLIN, january, entries, emptyMap(), showSeconds = false)

        assertThat(local.name).isEqualTo("GMT+9")
        assertThat(local.offset).isEqualTo(OffsetLabel.Ahead(8, 0))
    }

    @Test
    fun `a home that follows a device set by UTC offset is named by its real offset`() {
        val home = WorldClockRows.home(ZoneId.of("Etc/GMT-9"), T0, entries, emptyMap(), showSeconds = false)

        assertThat(home.city).isEqualTo("GMT+9")
    }
}
