package de.jeanlucmakiola.clockula.domain.repeat

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.SnapshotHolidayDayResolver
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RepeatRuleEvaluatorTest {

    private val holidays = SnapshotHolidayDayResolver(
        records = listOf(
            // 2026-10-01 Thursday: statutory holiday
            HolidayRecord(LocalDate.of(2026, 10, 1), HolidayKind.OFF_DAY, "国庆节", HolidaySource.BUILT_IN),
            // 2026-10-10 Saturday: makeup workday
            HolidayRecord(LocalDate.of(2026, 10, 10), HolidayKind.WORK_DAY, "国庆调休", HolidaySource.BUILT_IN),
        ),
        knownYears = setOf(2026),
    )

    @Test
    fun `smart workday and smart rest day respect holidays and makeup workdays`() {
        val nationalDay = LocalDate.of(2026, 10, 1)
        val makeupSat = LocalDate.of(2026, 10, 10)
        val normalFri = LocalDate.of(2026, 10, 9)
        val normalSun = LocalDate.of(2026, 10, 11)

        assertThat(RepeatRuleEvaluator.matches(RepeatRule.SmartWorkday, nationalDay, holidays)).isFalse()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.SmartWorkday, makeupSat, holidays)).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.SmartWorkday, normalFri, holidays)).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.SmartWorkday, normalSun, holidays)).isFalse()

        assertThat(RepeatRuleEvaluator.matches(RepeatRule.SmartRestDay, nationalDay, holidays)).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.SmartRestDay, makeupSat, holidays)).isFalse()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.SmartRestDay, normalSun, holidays)).isTrue()
    }

    @Test
    fun `composite logic with AllOf, AnyOf, Not and empty container`() {
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(RepeatCondition.AllOf(emptyList())), LocalDate.of(2026, 10, 9), holidays),
        ).isFalse()

        // Smart workday AND NOT day 9 of month
        val rule = RepeatRule.Custom(
            RepeatCondition.AllOf(
                listOf(
                    RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY),
                    RepeatCondition.Not(RepeatCondition.DaysOfMonth(setOf(9), includeLastDay = false)),
                ),
            ),
        )
        assertThat(RepeatRuleEvaluator.matches(rule, LocalDate.of(2026, 10, 9), holidays)).isFalse()
        assertThat(RepeatRuleEvaluator.matches(rule, LocalDate.of(2026, 10, 10), holidays)).isTrue()
        assertThat(RepeatRuleEvaluator.matches(rule, LocalDate.of(2026, 10, 12), holidays)).isTrue()
    }

    @Test
    fun `intervals, month-end, nth weekday, lunar leap modes, and solar terms evaluate accurately`() {
        val anchor = LocalDate.of(2026, 1, 1)
        val every3Days = RepeatRule.Custom(RepeatCondition.EveryNDays(anchor, 3))
        assertThat(RepeatRuleEvaluator.matches(every3Days, LocalDate.of(2026, 1, 1))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(every3Days, LocalDate.of(2026, 1, 2))).isFalse()
        assertThat(RepeatRuleEvaluator.matches(every3Days, LocalDate.of(2026, 1, 4))).isTrue()

        val biweeklyMon = RepeatRule.Custom(RepeatCondition.EveryNWeeks(LocalDate.of(2026, 1, 5), 2, RepeatDays.of(DayOfWeek.MONDAY)))
        assertThat(RepeatRuleEvaluator.matches(biweeklyMon, LocalDate.of(2026, 1, 5))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(biweeklyMon, LocalDate.of(2026, 1, 12))).isFalse()
        assertThat(RepeatRuleEvaluator.matches(biweeklyMon, LocalDate.of(2026, 1, 19))).isTrue()

        val lastDay = RepeatRule.Custom(RepeatCondition.DaysOfMonth(emptySet(), includeLastDay = true))
        assertThat(RepeatRuleEvaluator.matches(lastDay, LocalDate.of(2026, 2, 28))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(lastDay, LocalDate.of(2026, 2, 27))).isFalse()

        val lastFri = RepeatRule.Custom(RepeatCondition.NthWeekdayOfMonth(-1, DayOfWeek.FRIDAY))
        assertThat(RepeatRuleEvaluator.matches(lastFri, LocalDate.of(2026, 10, 30))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(lastFri, LocalDate.of(2026, 10, 23))).isFalse()

        val lunarLeapOnly = RepeatRule.Custom(
            RepeatCondition.LunarDateMatch(setOf(6), setOf(1), false, LeapMonthMode.LEAP_ONLY),
        )
        assertThat(RepeatRuleEvaluator.matches(lunarLeapOnly, LocalDate.of(2025, 6, 25))).isFalse()
        assertThat(RepeatRuleEvaluator.matches(lunarLeapOnly, LocalDate.of(2025, 7, 25))).isTrue()

        val spring = RepeatRule.Custom(RepeatCondition.SolarTermMatch(setOf(SolarTerm.START_OF_SPRING)))
        assertThat(RepeatRuleEvaluator.matches(spring, LocalDate.of(2026, 2, 4))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(spring, LocalDate.of(2026, 2, 5))).isFalse()
    }
}

