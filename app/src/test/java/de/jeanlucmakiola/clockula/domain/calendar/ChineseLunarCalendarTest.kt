package de.jeanlucmakiola.clockula.domain.calendar

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ChineseLunarCalendarTest {

    @Test
    fun `Spring Festivals 2024 to 2027 resolve to Lunar 1-1`() {
        val cases = listOf(
            LocalDate.of(2024, 2, 10) to 2024,
            LocalDate.of(2025, 1, 29) to 2025,
            LocalDate.of(2026, 2, 17) to 2026,
            LocalDate.of(2027, 2, 6) to 2027,
        )
        for ((gregorian, expectedLunarYear) in cases) {
            val lunar = ChineseLunarCalendar.toLunar(gregorian)
            assertThat(lunar).isNotNull()
            assertThat(lunar!!.year).isEqualTo(expectedLunarYear)
            assertThat(lunar.month).isEqualTo(1)
            assertThat(lunar.day).isEqualTo(1)
            assertThat(lunar.isLeapMonth).isFalse()
        }
    }

    @Test
    fun `leap months in 2023 and 2025 are identified correctly`() {
        val leapFeb2023 = ChineseLunarCalendar.toLunar(LocalDate.of(2023, 3, 22))
        assertThat(leapFeb2023).isNotNull()
        assertThat(leapFeb2023!!.month).isEqualTo(2)
        assertThat(leapFeb2023.day).isEqualTo(1)
        assertThat(leapFeb2023.isLeapMonth).isTrue()

        val leapJune2025 = ChineseLunarCalendar.toLunar(LocalDate.of(2025, 7, 25))
        assertThat(leapJune2025).isNotNull()
        assertThat(leapJune2025!!.year).isEqualTo(2025)
        assertThat(leapJune2025.month).isEqualTo(6)
        assertThat(leapJune2025.day).isEqualTo(1)
        assertThat(leapJune2025.isLeapMonth).isTrue()

        val regularJune2025 = ChineseLunarCalendar.toLunar(LocalDate.of(2025, 6, 25))
        assertThat(regularJune2025!!.month).isEqualTo(6)
        assertThat(regularJune2025.day).isEqualTo(1)
        assertThat(regularJune2025.isLeapMonth).isFalse()
    }

    @Test
    fun `traditional festivals and New Year Eve match lunar day and month-end`() {
        val dragonBoat2025 = ChineseLunarCalendar.toLunar(LocalDate.of(2025, 5, 31))
        assertThat(dragonBoat2025!!.month).isEqualTo(5)
        assertThat(dragonBoat2025.day).isEqualTo(5)

        val midAutumn2025 = ChineseLunarCalendar.toLunar(LocalDate.of(2025, 10, 6))
        assertThat(midAutumn2025!!.month).isEqualTo(8)
        assertThat(midAutumn2025.day).isEqualTo(15)

        // 2025-01-28 is 腊月廿九 (2024 lunar year end, last day of month = 29 days).
        val eve2024 = ChineseLunarCalendar.toLunar(LocalDate.of(2025, 1, 28))
        assertThat(eve2024!!.year).isEqualTo(2024)
        assertThat(eve2024.month).isEqualTo(12)
        assertThat(eve2024.isLastDayOfMonth).isTrue()
    }

    @Test
    fun `major solar terms match known dates`() {
        assertThat(ChineseLunarCalendar.solarTermOn(LocalDate.of(2025, 4, 4))).isEqualTo(SolarTerm.PURE_BRIGHTNESS)
        assertThat(ChineseLunarCalendar.solarTermOn(LocalDate.of(2025, 12, 21))).isEqualTo(SolarTerm.WINTER_SOLSTICE)
        assertThat(ChineseLunarCalendar.solarTermOn(LocalDate.of(2026, 2, 4))).isEqualTo(SolarTerm.START_OF_SPRING)
    }

    @Test
    fun `dates outside supported range safely return null`() {
        assertThat(ChineseLunarCalendar.toLunar(LocalDate.of(1899, 12, 31))).isNull()
        assertThat(ChineseLunarCalendar.toLunar(LocalDate.of(2101, 1, 1))).isNull()
        assertThat(ChineseLunarCalendar.solarTermOn(LocalDate.of(2101, 3, 21))).isNull()
    }
}

