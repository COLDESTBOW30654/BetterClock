package de.jeanlucmakiola.clockula.ui.common

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class WheelPickerMathTest {

    @Test
    fun `daysInYearMonth handles leap years, century rules, and month lengths`() {
        assertThat(daysInYearMonth(2024, 2)).isEqualTo(29)
        assertThat(daysInYearMonth(2025, 2)).isEqualTo(28)
        assertThat(daysInYearMonth(2000, 2)).isEqualTo(29)
        assertThat(daysInYearMonth(2100, 2)).isEqualTo(28)
        assertThat(daysInYearMonth(2026, 4)).isEqualTo(30)
        assertThat(daysInYearMonth(2026, 1)).isEqualTo(31)
        assertThat(daysInYearMonth(2026, 12)).isEqualTo(31)
    }

    @Test
    fun `to12Hour and to24Hour round-trip every hour of the day`() {
        assertThat(to12Hour(0)).isEqualTo(12 to false)
        assertThat(to12Hour(1)).isEqualTo(1 to false)
        assertThat(to12Hour(11)).isEqualTo(11 to false)
        assertThat(to12Hour(12)).isEqualTo(12 to true)
        assertThat(to12Hour(13)).isEqualTo(1 to true)
        assertThat(to12Hour(23)).isEqualTo(11 to true)

        for (hour24 in 0..23) {
            val (hour12, isPm) = to12Hour(hour24)
            assertThat(to24Hour(hour12, isPm)).isEqualTo(hour24)
        }
    }
}
