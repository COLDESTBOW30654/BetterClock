package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.util.Locale

/** "Week starts on" (#30): the locale's day unless one is pinned, and a stored value never throws. */
class WeekStartPrefTest {

    @Test
    fun `automatic follows the locale`() {
        assertThat(WeekStartPref.Auto.resolveFirstDay(Locale.GERMANY)).isEqualTo(DayOfWeek.MONDAY)
        assertThat(WeekStartPref.Auto.resolveFirstDay(Locale.US)).isEqualTo(DayOfWeek.SUNDAY)
    }

    @Test
    fun `a pinned day wins over the locale`() {
        assertThat(WeekStartPref.Day(DayOfWeek.MONDAY).resolveFirstDay(Locale.US)).isEqualTo(DayOfWeek.MONDAY)
        assertThat(WeekStartPref.Day(DayOfWeek.SATURDAY).resolveFirstDay(Locale.GERMANY))
            .isEqualTo(DayOfWeek.SATURDAY)
    }

    @Test
    fun `the regional first-day extension is honoured`() {
        val germanSundays = Locale.forLanguageTag("de-DE-u-fw-sun")

        assertThat(WeekStartPref.Auto.resolveFirstDay(germanSundays)).isEqualTo(DayOfWeek.SUNDAY)
    }

    @Test
    fun `every option round-trips through its stored value`() {
        WeekStartPref.OPTIONS.forEach { option ->
            assertThat(WeekStartPref.parse(option.storageValue)).isEqualTo(option)
        }
    }

    @Test
    fun `absent or unknown reads as automatic`() {
        assertThat(WeekStartPref.parse(null)).isEqualTo(WeekStartPref.Auto)
        assertThat(WeekStartPref.parse("FUNDAY")).isEqualTo(WeekStartPref.Auto)
        assertThat(WeekStartPref.parse("monday")).isEqualTo(WeekStartPref.Auto)
    }

    @Test
    fun `the options are automatic then monday to sunday`() {
        assertThat(WeekStartPref.OPTIONS.first()).isEqualTo(WeekStartPref.Auto)
        assertThat(WeekStartPref.OPTIONS.drop(1))
            .containsExactlyElementsIn(DayOfWeek.entries.map(WeekStartPref::Day))
            .inOrder()
    }
}
