package de.jeanlucmakiola.clockula.domain.repeat

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.holiday.SnapshotHolidayDayResolver
import org.junit.jupiter.api.Test
import java.time.LocalDate

class RepeatRuleValidatorTest {

    @Test
    fun `contradictory rule warns NoUpcomingMatch without throwing`() {
        val rule = RepeatRule.Custom(
            RepeatCondition.AllOf(
                listOf(
                    RepeatCondition.HolidayState(HolidayMatcher.WORKDAY),
                    RepeatCondition.HolidayState(HolidayMatcher.REST_DAY),
                ),
            ),
        )
        val result = RepeatRuleValidator.validate(rule, LocalDate.of(2026, 12, 22))
        assertThat(result.isValid).isTrue()
        assertThat(result.warnings).contains(RuleValidationIssue.NoUpcomingMatch)
    }

    @Test
    fun `smart workday reports missing future holiday year`() {
        val resolver = SnapshotHolidayDayResolver(emptyList(), knownYears = setOf(2026))
        val result = RepeatRuleValidator.validate(RepeatRule.SmartWorkday, LocalDate.of(2026, 12, 22), resolver)
        assertThat(result.warnings).contains(RuleValidationIssue.MissingHolidayYears(listOf(2027)))
    }

    @Test
    fun `exceeding max depth reports error`() {
        var node: RepeatCondition = RepeatCondition.HolidayState(HolidayMatcher.WORKDAY)
        repeat(RepeatRuleLimits.MAX_DEPTH + 1) { node = RepeatCondition.Not(node) }
        val result = RepeatRuleValidator.validate(RepeatRule.Custom(node), LocalDate.of(2026, 12, 22))
        assertThat(result.errors).contains(RuleValidationIssue.MaxDepthExceeded)
    }
}

