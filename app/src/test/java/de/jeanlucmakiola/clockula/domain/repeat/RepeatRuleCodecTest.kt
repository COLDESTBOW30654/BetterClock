package de.jeanlucmakiola.clockula.domain.repeat

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.repeat.RepeatRuleCodec
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RepeatRuleCodecTest {

    @Test
    fun `round trips SmartWorkday, SmartRestDay and complex Custom rule`() {
        assertThat(RepeatRuleCodec.decodeRule(RepeatRuleCodec.encodeRule(RepeatRule.SmartWorkday)))
            .isEqualTo(RepeatRule.SmartWorkday)
        assertThat(RepeatRuleCodec.decodeRule(RepeatRuleCodec.encodeRule(RepeatRule.SmartRestDay)))
            .isEqualTo(RepeatRule.SmartRestDay)

        val custom = RepeatRule.Custom(
            RepeatCondition.AllOf(
                listOf(
                    RepeatCondition.HolidayState(HolidayMatcher.SMART_WORKDAY),
                    RepeatCondition.AnyOf(
                        listOf(
                            RepeatCondition.DaysOfWeek(RepeatDays.WEEKDAYS),
                            RepeatCondition.LunarDateMatch(setOf(1, 6), setOf(1, 15), true, LeapMonthMode.BOTH),
                            RepeatCondition.SolarTermMatch(setOf(SolarTerm.START_OF_SPRING, SolarTerm.WINTER_SOLSTICE)),
                            RepeatCondition.EveryNWeeks(LocalDate.of(2026, 1, 5), 2, RepeatDays.of(DayOfWeek.MONDAY)),
                            RepeatCondition.NthWeekdayOfMonth(-1, DayOfWeek.FRIDAY),
                        ),
                    ),
                    RepeatCondition.Not(RepeatCondition.ExactDates(setOf(LocalDate.of(2026, 10, 1)))),
                ),
            ),
        )
        val encoded = RepeatRuleCodec.encodeRule(custom)
        assertThat(encoded).isNotNull()
        assertThat(RepeatRuleCodec.decodeRule(encoded)).isEqualTo(custom)
    }

    @Test
    fun `corrupt JSON degrades to null instead of throwing`() {
        assertThat(RepeatRuleCodec.decodeRule("{not-json")).isNull()
        assertThat(RepeatRuleCodec.decodeRule("{\"v\":1,\"rule\":{\"type\":\"future_unknown\"}}")).isNull()
        assertThat(RepeatRuleCodec.encodeRule(RepeatRule.Once)).isNull()
        assertThat(RepeatRuleCodec.encodeRule(RepeatRule.Weekly(RepeatDays.WEEKDAYS))).isNull()
    }
}

