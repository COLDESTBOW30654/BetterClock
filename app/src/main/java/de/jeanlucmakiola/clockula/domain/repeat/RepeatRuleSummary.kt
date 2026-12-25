package de.jeanlucmakiola.clockula.domain.repeat

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.RepeatDaysOrder
import java.time.DayOfWeek

sealed interface RepeatRuleSummary {
    data object Once : RepeatRuleSummary
    data object EveryDay : RepeatRuleSummary
    data object Weekdays : RepeatRuleSummary
    data object Weekends : RepeatRuleSummary
    data class SomeDays(val days: List<DayOfWeek>) : RepeatRuleSummary
    data object SmartWorkday : RepeatRuleSummary
    data object SmartRestDay : RepeatRuleSummary
    data class Custom(val nodeCount: Int, val root: RepeatCondition) : RepeatRuleSummary
}

object RepeatRuleSummaryOf {
    fun from(rule: RepeatRule, firstDayOfWeek: DayOfWeek): RepeatRuleSummary = when (rule) {
        RepeatRule.Once -> RepeatRuleSummary.Once
        is RepeatRule.Weekly -> when (rule.days.mask) {
            RepeatDays.NONE.mask -> RepeatRuleSummary.Once
            RepeatDays.EVERY_DAY.mask -> RepeatRuleSummary.EveryDay
            RepeatDays.WEEKDAYS.mask -> RepeatRuleSummary.Weekdays
            RepeatDays.WEEKENDS.mask -> RepeatRuleSummary.Weekends
            else -> RepeatRuleSummary.SomeDays(
                RepeatDaysOrder.startingAt(firstDayOfWeek).filter { it in rule.days },
            )
        }
        RepeatRule.SmartWorkday -> RepeatRuleSummary.SmartWorkday
        RepeatRule.SmartRestDay -> RepeatRuleSummary.SmartRestDay
        is RepeatRule.Custom -> RepeatRuleSummary.Custom(
            nodeCount = RepeatRuleValidator.countNodes(rule.root),
            root = rule.root,
        )
    }
}

