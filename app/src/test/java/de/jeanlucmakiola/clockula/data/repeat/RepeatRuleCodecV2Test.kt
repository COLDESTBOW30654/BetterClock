package de.jeanlucmakiola.clockula.data.repeat

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.CompareOp
import de.jeanlucmakiola.clockula.domain.repeat.DateMetricKind
import de.jeanlucmakiola.clockula.domain.repeat.DayKindFilter
import de.jeanlucmakiola.clockula.domain.repeat.LabelMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.LunarSpecialKind
import de.jeanlucmakiola.clockula.domain.repeat.MathOp
import de.jeanlucmakiola.clockula.domain.repeat.NumberExpr
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.StreakPosition
import de.jeanlucmakiola.clockula.domain.repeat.TimeCompareOp
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import de.jeanlucmakiola.clockula.domain.repeat.WeekParityMode
import de.jeanlucmakiola.clockula.domain.repeat.WeekdayMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.WorkdayPeriod
import org.junit.jupiter.api.Test
import java.time.DayOfWeek

class RepeatRuleCodecV2Test {

    @Test
    fun `round trips all v2 condition types, number expressions and variables`() {
        val rule = RepeatRule.Custom(
            root = RepeatCondition.AllOf(
                listOf(
                    RepeatCondition.Xor(
                        listOf(
                            RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_WORKDAY, StreakPosition.LAST_DAY),
                            RepeatCondition.WorkdayPositionInPeriod(WorkdayPeriod.MONTH, 1, fromEnd = true),
                        ),
                    ),
                    RepeatCondition.AtLeastN(
                        2,
                        listOf(
                            RepeatCondition.WorkdayWithWeekday(
                                DayKindFilter.SMART_REST_DAY,
                                RepeatDays.of(DayOfWeek.SUNDAY),
                                WeekdayMatchMode.RUN_CONTAINS,
                            ),
                            RepeatCondition.WeekParity(WeekParityMode.ODD_WEEK),
                            RepeatCondition.QuarterOfYear(setOf(1, 4)),
                            RepeatCondition.LeapYear,
                        ),
                    ),
                    RepeatCondition.IfThenElse(
                        RepeatCondition.DateOffset(1, RepeatCondition.LunarSpecialDay(LunarSpecialKind.SPRING_FESTIVAL)),
                        RepeatCondition.DayOfYearRange(1, 100),
                        RepeatCondition.MonthDaysFromEnd(setOf(1, 2)),
                    ),
                    RepeatCondition.YearlyDate(10, 1),
                    RepeatCondition.SolarTermOffset(SolarTerm.WINTER_SOLSTICE, -1),
                    RepeatCondition.CompareNumbers(
                        NumberExpr.BinaryOp(
                            MathOp.ADD,
                            NumberExpr.DateMetric(DateMetricKind.STREAK_LENGTH),
                            NumberExpr.VarNumberRead("offset"),
                        ),
                        CompareOp.GTE,
                        NumberExpr.Abs(NumberExpr.Literal(-5)),
                    ),
                    RepeatCondition.VarBoolRead("enabledFlag"),
                    RepeatCondition.AlarmTimeCompare(TimeCompareOp.BETWEEN, TimeOfDay(6, 0), TimeOfDay(9, 0)),
                    RepeatCondition.AlarmLabelMatch(LabelMatchMode.CONTAINS, "工作", ignoreCase = true),
                    RepeatCondition.AlarmKindMatch(repeatingOnly = true),
                    RepeatCondition.AlarmIdMatch(setOf(1L, 3L)),
                ),
            ),
            variables = listOf(
                AlarmVariableDecl("enabledFlag", VariableType.BOOLEAN, initialBool = true),
                AlarmVariableDecl("offset", VariableType.NUMBER, initialNumber = 2),
            ),
        )
        val encoded = RepeatRuleCodec.encodeRule(rule)
        assertThat(encoded).isNotNull()
        assertThat(encoded).contains("\"v\":2")
        assertThat(RepeatRuleCodec.decodeRule(encoded)).isEqualTo(rule)
    }

    @Test
    fun `v1 envelope still decodes cleanly`() {
        val v1Json = """
            {"v":1,"rule":{"type":"smart_workday"}}
        """.trimIndent()
        assertThat(RepeatRuleCodec.decodeRule(v1Json)).isEqualTo(RepeatRule.SmartWorkday)
    }
}
