package de.jeanlucmakiola.clockula.domain.worldclock

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.NEW_YORK
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.UTC_ZONE
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.time.Instant

/**
 * §5.3 — 27 cases. Both offsets are read **at the instant**, which is the whole
 * DST story: Berlin↔Sydney is ten hours apart in January and eight in July, and
 * a subtraction of standard offsets would get both wrong (D7).
 */
class ZoneComparisonTest {

    private val kolkata: ZoneId = ZoneId.of("Asia/Kolkata")
    private val kathmandu: ZoneId = ZoneId.of("Asia/Kathmandu")
    private val kiritimati: ZoneId = ZoneId.of("Pacific/Kiritimati")
    private val honolulu: ZoneId = ZoneId.of("Pacific/Honolulu")
    private val niue: ZoneId = ZoneId.of("Pacific/Niue")
    private val sydney: ZoneId = ZoneId.of("Australia/Sydney")

    /** 2024-01-15T12:00:00Z — southern summer, northern winter. */
    private val january: Instant = Instant.fromEpochMilliseconds(1_705_320_000_000L)

    /** 2024-07-15T12:00:00Z — the other way round. */
    private val july: Instant = Instant.fromEpochMilliseconds(1_721_044_800_000L)

    /** 2024-03-31T00:30:00Z — half an hour before Berlin springs forward. */
    private val beforeSpringForward: Instant = Instant.fromEpochMilliseconds(1_711_845_000_000L)

    /** 2024-03-31T01:30:00Z — half an hour after. */
    private val afterSpringForward: Instant = Instant.fromEpochMilliseconds(1_711_848_600_000L)

    // --- compare ---

    /** §5.3 #1 */
    @Test
    fun `New York is six hours behind Berlin on the same calendar day`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = NEW_YORK, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(-360)
        assertThat(comparison.dayDifference).isEqualTo(0)
        assertThat(comparison.localDateTime).isEqualTo(LocalDateTime.parse("2023-11-14T17:13:20"))
    }

    /** §5.3 #2 */
    @Test
    fun `Kolkata is four and a half hours ahead of Berlin and already tomorrow`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = kolkata, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(270)
        assertThat(comparison.dayDifference).isEqualTo(1)
        assertThat(comparison.localDateTime).isEqualTo(LocalDateTime.parse("2023-11-15T03:43:20"))
    }

    /** §5.3 #3 */
    @Test
    fun `a forty-five-minute zone survives the arithmetic`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = kathmandu, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(285)
    }

    /** §5.3 #4 */
    @Test
    fun `UTC is one hour behind Berlin in November`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = UTC_ZONE, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(-60)
        assertThat(comparison.dayDifference).isEqualTo(0)
    }

    /** §5.3 #5 */
    @Test
    fun `a zone compared with itself is the same time on the same day`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = BERLIN, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(0)
        assertThat(comparison.dayDifference).isEqualTo(0)
    }

    /** §5.3 #6 */
    @Test
    fun `Kiritimati is thirteen hours ahead of Berlin and a day on`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = kiritimati, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(780)
        assertThat(comparison.dayDifference).isEqualTo(1)
    }

    /** §5.3 #7 */
    @Test
    fun `the extreme pair is exactly one day apart`() {
        val comparison = ZoneComparisons.compare(home = kiritimati, other = honolulu, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(-1440)
        assertThat(comparison.dayDifference).isEqualTo(-1)
    }

    /** §5.3 #8 */
    @Test
    fun `twenty-five hours is still one calendar day`() {
        val comparison = ZoneComparisons.compare(home = kiritimati, other = niue, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(-1500)
        assertThat(comparison.dayDifference).isEqualTo(-1)
    }

    /** §5.3 #9 */
    @Test
    fun `Sydney is ten hours ahead of Berlin in January`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = sydney, at = january)

        assertThat(comparison.offsetMinutes).isEqualTo(600)
    }

    /** §5.3 #10 */
    @Test
    fun `Sydney is eight hours ahead of Berlin in July`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = sydney, at = july)

        assertThat(comparison.offsetMinutes).isEqualTo(480)
    }

    /** §5.3 #11 */
    @Test
    fun `the spring-forward transition moves the difference by an hour`() {
        val before = ZoneComparisons.compare(home = UTC_ZONE, other = BERLIN, at = beforeSpringForward)
        val after = ZoneComparisons.compare(home = UTC_ZONE, other = BERLIN, at = afterSpringForward)

        assertThat(before.offsetMinutes).isEqualTo(60)
        assertThat(after.offsetMinutes).isEqualTo(120)
    }

    /** §5.3 #12 */
    @Test
    fun `the local time across the gap is the platform's answer, not ours`() {
        val comparison = ZoneComparisons.compare(home = UTC_ZONE, other = BERLIN, at = afterSpringForward)

        assertThat(comparison.localDateTime).isEqualTo(LocalDateTime.parse("2024-03-31T03:30"))
    }

    /** §5.3 #13 */
    @Test
    fun `the comparison is antisymmetric`() {
        val zones = listOf(BERLIN, NEW_YORK, kolkata, kiritimati)

        for (a in zones) {
            for (b in zones) {
                assertThat(ZoneComparisons.compare(a, b, T0).offsetMinutes)
                    .isEqualTo(-ZoneComparisons.compare(b, a, T0).offsetMinutes)
            }
        }
    }

    /** §5.3 #14 */
    @Test
    fun `the day difference comes from the dates and not from the offset`() {
        val comparison = ZoneComparisons.compare(home = BERLIN, other = honolulu, at = T0)

        assertThat(comparison.offsetMinutes).isEqualTo(-660)
        assertThat(comparison.dayDifference).isEqualTo(0)
    }

    // --- utcOffsetMinutes ---

    /** §5.3 #15 */
    @Test
    fun `the UTC offset is read from the zone's own rules`() {
        assertThat(ZoneComparisons.utcOffsetMinutes(BERLIN, T0)).isEqualTo(60)
        assertThat(ZoneComparisons.utcOffsetMinutes(NEW_YORK, T0)).isEqualTo(-300)
        assertThat(ZoneComparisons.utcOffsetMinutes(kolkata, T0)).isEqualTo(330)
        assertThat(ZoneComparisons.utcOffsetMinutes(kathmandu, T0)).isEqualTo(345)
        assertThat(ZoneComparisons.utcOffsetMinutes(kiritimati, T0)).isEqualTo(840)
        assertThat(ZoneComparisons.utcOffsetMinutes(UTC_ZONE, T0)).isEqualTo(0)
    }

    /** §5.3 #16 */
    @Test
    fun `the UTC offset follows summer time`() {
        assertThat(ZoneComparisons.utcOffsetMinutes(BERLIN, july)).isEqualTo(120)
    }

    // --- labelFor ---

    /** §5.3 #17 */
    @Test
    fun `no difference is the Same label, not a zero-hour one`() {
        assertThat(ZoneOffsetFormat.labelFor(0)).isEqualTo(OffsetLabel.Same)
    }

    /** §5.3 #18 */
    @Test
    fun `a positive difference is Ahead, with the magnitude split`() {
        assertThat(ZoneOffsetFormat.labelFor(270)).isEqualTo(OffsetLabel.Ahead(4, 30))
        assertThat(ZoneOffsetFormat.labelFor(285)).isEqualTo(OffsetLabel.Ahead(4, 45))
        assertThat(ZoneOffsetFormat.labelFor(780)).isEqualTo(OffsetLabel.Ahead(13, 0))
    }

    /** §5.3 #19 */
    @Test
    fun `a negative difference is Behind, with a non-negative magnitude`() {
        assertThat(ZoneOffsetFormat.labelFor(-360)).isEqualTo(OffsetLabel.Behind(6, 0))
        assertThat(ZoneOffsetFormat.labelFor(-60)).isEqualTo(OffsetLabel.Behind(1, 0))
        assertThat(ZoneOffsetFormat.labelFor(-1440)).isEqualTo(OffsetLabel.Behind(24, 0))
    }

    /** §5.3 #20 */
    @Test
    fun `a sub-hour difference carries zero hours rather than a missing variant`() {
        assertThat(ZoneOffsetFormat.labelFor(45)).isEqualTo(OffsetLabel.Ahead(0, 45))
        assertThat(ZoneOffsetFormat.labelFor(-30)).isEqualTo(OffsetLabel.Behind(0, 30))
    }

    /** §5.3 #21 */
    @Test
    fun `every reachable difference splits into a non-negative hours and minutes`() {
        for (minutes in -1500..1500) {
            when (val label = ZoneOffsetFormat.labelFor(minutes)) {
                is OffsetLabel.Same -> assertThat(minutes).isEqualTo(0)
                is OffsetLabel.Ahead -> {
                    assertThat(label.hours).isAtLeast(0)
                    assertThat(label.minutes).isIn(0..59)
                    assertThat(label.hours * 60 + label.minutes).isEqualTo(minutes)
                }
                is OffsetLabel.Behind -> {
                    assertThat(label.hours).isAtLeast(0)
                    assertThat(label.minutes).isIn(0..59)
                    assertThat(label.hours * 60 + label.minutes).isEqualTo(-minutes)
                }
            }
        }
    }

    // --- dayLabelFor ---

    /** §5.3 #22 */
    @Test
    fun `the three reachable day differences read as yesterday, today and tomorrow`() {
        assertThat(ZoneOffsetFormat.dayLabelFor(-1)).isEqualTo(DayLabel.YESTERDAY)
        assertThat(ZoneOffsetFormat.dayLabelFor(0)).isEqualTo(DayLabel.TODAY)
        assertThat(ZoneOffsetFormat.dayLabelFor(1)).isEqualTo(DayLabel.TOMORROW)
    }

    /** §5.3 #23 */
    @Test
    fun `an unreachable day difference is clamped rather than unhandled`() {
        assertThat(ZoneOffsetFormat.dayLabelFor(-7)).isEqualTo(DayLabel.YESTERDAY)
        assertThat(ZoneOffsetFormat.dayLabelFor(7)).isEqualTo(DayLabel.TOMORROW)
    }

    // --- gmtLabel ---

    /** §5.3 #24 */
    @Test
    fun `a whole-hour offset reads as GMT and its hours`() {
        assertThat(ZoneOffsetFormat.gmtLabel(0)).isEqualTo("GMT")
        assertThat(ZoneOffsetFormat.gmtLabel(60)).isEqualTo("GMT+1")
        assertThat(ZoneOffsetFormat.gmtLabel(-300)).isEqualTo("GMT-5")
        assertThat(ZoneOffsetFormat.gmtLabel(840)).isEqualTo("GMT+14")
    }

    /** §5.3 #25 */
    @Test
    fun `a part-hour offset carries its minutes`() {
        assertThat(ZoneOffsetFormat.gmtLabel(330)).isEqualTo("GMT+5:30")
        assertThat(ZoneOffsetFormat.gmtLabel(345)).isEqualTo("GMT+5:45")
        assertThat(ZoneOffsetFormat.gmtLabel(-210)).isEqualTo("GMT-3:30")
    }

    /** §5.3 #26 */
    @Test
    fun `an hourless negative offset still carries its sign`() {
        assertThat(ZoneOffsetFormat.gmtLabel(-30)).isEqualTo("GMT-0:30")
    }

    /** §5.3 #27 */
    @Test
    fun `every quarter-hour offset formats as ASCII in the GMT shape`() {
        val shape = Regex("""^GMT([+-]\d{1,2}(:\d{2})?)?$""")

        for (minutes in -900..900 step 15) {
            val label = ZoneOffsetFormat.gmtLabel(minutes)

            assertThat(label).matches(shape.pattern)
            assertThat(label.all { it.code in 32..126 }).isTrue()
        }
    }
}
