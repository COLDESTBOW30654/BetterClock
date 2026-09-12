package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.time.DayOfWeek

/**
 * The four named masks get their own word; anything else is the days
 * themselves, ordered from the locale's first day of week (M5 D28).
 */
class RepeatSummaryTest {

    @Test
    fun `no days at all is once`() {
        val summary = RepeatDaysSummary.of(RepeatDays.NONE, DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(RepeatSummary.Once)
    }

    @Test
    fun `every day has its own word`() {
        val summary = RepeatDaysSummary.of(RepeatDays.EVERY_DAY, DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(RepeatSummary.EveryDay)
    }

    @Test
    fun `monday to friday is weekdays`() {
        val summary = RepeatDaysSummary.of(RepeatDays.WEEKDAYS, DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(RepeatSummary.Weekdays)
    }

    @Test
    fun `saturday and sunday is weekends`() {
        val summary = RepeatDaysSummary.of(RepeatDays.WEEKENDS, DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(RepeatSummary.Weekends)
    }

    @Test
    fun `an arbitrary mask lists its days from monday when monday is first`() {
        val mask = RepeatDays.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)

        val summary = RepeatDaysSummary.of(mask, DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(
            RepeatSummary.SomeDays(listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
        )
    }

    @Test
    fun `a sunday-first locale puts sunday before monday`() {
        val mask = RepeatDays.of(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)

        val summary = RepeatDaysSummary.of(mask, DayOfWeek.SUNDAY)

        assertThat(summary).isEqualTo(
            RepeatSummary.SomeDays(listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY)),
        )
    }

    @Test
    fun `the same mask in a monday-first locale puts sunday last`() {
        val mask = RepeatDays.of(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)

        val summary = RepeatDaysSummary.of(mask, DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(
            RepeatSummary.SomeDays(listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)),
        )
    }

    @Test
    fun `a single day is that day alone`() {
        val summary = RepeatDaysSummary.of(RepeatDays.of(DayOfWeek.THURSDAY), DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(RepeatSummary.SomeDays(listOf(DayOfWeek.THURSDAY)))
    }

    @Test
    fun `six of seven days is not shortened to a word`() {
        val mask = RepeatDays.of(DayOfWeek.entries.toSet() - DayOfWeek.SUNDAY)

        val summary = RepeatDaysSummary.of(mask, DayOfWeek.MONDAY)

        assertThat(summary).isEqualTo(
            RepeatSummary.SomeDays(
                listOf(
                    DayOfWeek.MONDAY,
                    DayOfWeek.TUESDAY,
                    DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY,
                    DayOfWeek.FRIDAY,
                    DayOfWeek.SATURDAY,
                ),
            ),
        )
    }

    @Test
    fun `every mask in every locale summarises its own days, in locale order`() {
        for (mask in 0..RepeatDays.ALL_MASK) {
            val repeatDays = RepeatDays.fromMask(mask)
            for (first in DayOfWeek.entries) {
                val summary = RepeatDaysSummary.of(repeatDays, first)
                val expectedOrder = RepeatDaysOrder.startingAt(first).filter { it in repeatDays }

                assertWithMessage("mask %s from %s", mask, first)
                    .that(if (summary is RepeatSummary.SomeDays) summary.days else expectedOrder)
                    .isEqualTo(expectedOrder)
            }
        }
    }
}
