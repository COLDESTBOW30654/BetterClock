package de.jeanlucmakiola.clockula.domain.repeat

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.SnapshotHolidayDayResolver
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RepeatRuleEvaluatorExtendedTest {

    private val friday = LocalDate.of(2026, 10, 16)
    private val saturday = LocalDate.of(2026, 10, 17)
    private val sunday = LocalDate.of(2026, 10, 18)

    @Test
    fun `xor and atLeastN and ifThenElse evaluate correctly`() {
        val xor = RepeatCondition.Xor(
            listOf(
                RepeatCondition.DaysOfWeek(RepeatDays.of(DayOfWeek.FRIDAY)),
                RepeatCondition.QuarterOfYear(setOf(4)),
            ),
        )
        // Friday in Q4 -> both true -> XOR false
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(xor), friday)).isFalse()
        // Saturday in Q4 -> only Q4 true -> XOR true
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(xor), saturday)).isTrue()

        val atLeast2 = RepeatCondition.AtLeastN(
            n = 2,
            children = listOf(
                RepeatCondition.LeapYear,
                RepeatCondition.QuarterOfYear(setOf(4)),
                RepeatCondition.DaysOfWeek(RepeatDays.of(DayOfWeek.FRIDAY)),
            ),
        )
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(atLeast2), friday)).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(atLeast2), saturday)).isFalse()

        val ite = RepeatCondition.IfThenElse(
            condition = RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY),
            thenBranch = RepeatCondition.DaysOfWeek(RepeatDays.of(DayOfWeek.FRIDAY)),
            elseBranch = RepeatCondition.DaysOfWeek(RepeatDays.of(DayOfWeek.SUNDAY)),
        )
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(ite), friday)).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(ite), saturday)).isFalse()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(ite), sunday)).isTrue()
    }

    @Test
    fun `date offset, streak match, workday in period and workday with weekday work`() {
        val entries = listOf(
            HolidayRecord(LocalDate.of(2026, 10, 1), HolidayKind.OFF_DAY, "国庆", HolidaySource.BUILT_IN),
            HolidayRecord(LocalDate.of(2026, 10, 2), HolidayKind.OFF_DAY, "国庆", HolidaySource.BUILT_IN),
            HolidayRecord(LocalDate.of(2026, 10, 10), HolidayKind.WORK_DAY, "调休", HolidaySource.BUILT_IN),
        )
        val resolver = SnapshotHolidayDayResolver(entries, knownYears = setOf(2026))

        // Day before statutory holiday
        val beforeHoliday = RepeatCondition.DateOffset(
            offsetDays = 1,
            condition = RepeatCondition.HolidayState(HolidayMatcher.STATUTORY_OFF_DAY),
        )
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(beforeHoliday), LocalDate.of(2026, 9, 30), resolver),
        ).isTrue()
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(beforeHoliday), LocalDate.of(2026, 10, 15), resolver),
        ).isFalse()

        val lastWorkday = RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_WORKDAY, StreakPosition.LAST_DAY)
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(lastWorkday), LocalDate.of(2026, 9, 30), resolver),
        ).isTrue()
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(lastWorkday), LocalDate.of(2026, 10, 10), resolver),
        ).isTrue()

        val runContainsSat = RepeatCondition.WorkdayWithWeekday(
            target = DayKindFilter.SMART_WORKDAY,
            days = RepeatDays.of(DayOfWeek.SATURDAY),
            matchMode = WeekdayMatchMode.RUN_CONTAINS,
        )
        // Oct 9 (Fri) is in the same Mon-Sat workday streak as Oct 10 (Sat makeup)
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(runContainsSat), LocalDate.of(2026, 10, 9), resolver),
        ).isTrue()
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(runContainsSat), friday, resolver),
        ).isFalse()

        val firstMonthWorkday = RepeatCondition.WorkdayPositionInPeriod(WorkdayPeriod.MONTH, 1, fromEnd = false)
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(firstMonthWorkday), LocalDate.of(2026, 10, 5), resolver),
        ).isTrue()
    }

    @Test
    fun `calendar parity, quarter, leap year, day of year, month end, yearly, solar term and lunar special work`() {
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(RepeatCondition.LeapYear), LocalDate.of(2024, 2, 29)),
        ).isTrue()
        assertThat(
            RepeatRuleEvaluator.matches(RepeatRule.Custom(RepeatCondition.LeapYear), LocalDate.of(2026, 2, 1)),
        ).isFalse()

        val q1 = RepeatCondition.QuarterOfYear(setOf(1))
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(q1), LocalDate.of(2026, 3, 31))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(q1), LocalDate.of(2026, 4, 1))).isFalse()

        val doy = RepeatCondition.DayOfYearRange(1, 10)
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(doy), LocalDate.of(2026, 1, 5))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(doy), LocalDate.of(2026, 1, 11))).isFalse()

        val mEnd = RepeatCondition.MonthDaysFromEnd(setOf(1))
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(mEnd), LocalDate.of(2026, 2, 28))).isTrue()
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(mEnd), LocalDate.of(2026, 2, 27))).isFalse()

        val yearly = RepeatCondition.YearlyDate(12, 25)
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(yearly), LocalDate.of(2026, 12, 25))).isTrue()

        val parity = RepeatCondition.WeekParity(WeekParityMode.EVEN_WEEK)
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(parity), LocalDate.of(2026, 1, 8))).isTrue()

        // 2026 Spring Festival is 2026-02-17, Eve is 2026-02-16
        val eve = RepeatCondition.LunarSpecialDay(LunarSpecialKind.NEW_YEARS_EVE)
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(eve), LocalDate.of(2026, 2, 16))).isTrue()

        // Solar term offset: 2026 Start of Spring is 2026-02-04 -> +1 is 2026-02-05
        val termPlus1 = RepeatCondition.SolarTermOffset(SolarTerm.START_OF_SPRING, 1)
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(termPlus1), LocalDate.of(2026, 2, 5))).isTrue()
    }

    @Test
    fun `number expression comparison and div by zero are safe and support variables`() {
        val safeDiv = RepeatCondition.CompareNumbers(
            left = NumberExpr.BinaryOp(MathOp.DIV, NumberExpr.Literal(10), NumberExpr.Literal(0)),
            op = CompareOp.EQ,
            right = NumberExpr.Literal(0),
        )
        assertThat(RepeatRuleEvaluator.matches(RepeatRule.Custom(safeDiv), friday)).isTrue()

        val withVar = RepeatRule.Custom(
            root = RepeatCondition.AllOf(
                listOf(
                    RepeatCondition.VarBoolRead("flag"),
                    RepeatCondition.CompareNumbers(
                        left = NumberExpr.BinaryOp(
                            MathOp.ADD,
                            NumberExpr.VarNumberRead("k"),
                            NumberExpr.DateMetric(DateMetricKind.STREAK_LENGTH),
                        ),
                        op = CompareOp.EQ,
                        right = NumberExpr.Literal(8),
                    ),
                ),
            ),
            variables = listOf(
                AlarmVariableDecl("flag", VariableType.BOOLEAN, initialBool = true),
                AlarmVariableDecl("k", VariableType.NUMBER, initialNumber = 3),
            ),
        )
        val (matched, trace) = RepeatRuleEvaluator.evaluateWithTrace(
            withVar,
            AlarmEvaluationContext(date = friday, holidays = HolidayDayResolver.WEEKDAY_FALLBACK),
        )
        assertThat(matched).isTrue()
        assertThat(trace.entries).isNotEmpty()
    }
}
