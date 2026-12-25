package de.jeanlucmakiola.clockula.domain.repeat

import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.RepeatDays
import java.time.DayOfWeek

/** 单闹钟内置预设模板标识（标题与说明经 `strings.xml` 三语映射）。 */
enum class RepeatPresetId {
    LAST_WORKDAY,
    LAST_REST_DAY,
    SIXTH_CONSECUTIVE_WORKDAY,
    LAST_WORKDAY_OF_MONTH,
    FIRST_WORKDAY_OF_MONTH,
    WORKDAY_WEDNESDAY,
    ALTERNATING_WEEKS_BIG_SMALL,
    DAY_BEFORE_HOLIDAY,
    LUNAR_FIRST_AND_FIFTEENTH,
}

/** 全局规则内置预设模板标识。 */
enum class GlobalPresetId {
    LAST_REST_DAY_DELAY_30_MATH,
    MAKEUP_WORKDAY_EARLY_10_RAMP,
    SKIP_WORK_ALARMS_ON_HOLIDAY,
}

/** 纯 JVM 内置一键示范积木模板库。 */
object RulePresetLibrary {

    fun conditionPreset(id: RepeatPresetId): RepeatCondition = when (id) {
        RepeatPresetId.LAST_WORKDAY -> RepeatCondition.WorkdayStreakMatch(
            target = DayKindFilter.SMART_WORKDAY,
            position = StreakPosition.LAST_DAY,
        )
        RepeatPresetId.LAST_REST_DAY -> RepeatCondition.WorkdayStreakMatch(
            target = DayKindFilter.SMART_REST_DAY,
            position = StreakPosition.LAST_DAY,
        )
        RepeatPresetId.SIXTH_CONSECUTIVE_WORKDAY -> RepeatCondition.WorkdayStreakMatch(
            target = DayKindFilter.SMART_WORKDAY,
            position = StreakPosition.NTH_FROM_START,
            nth = 6,
        )
        RepeatPresetId.LAST_WORKDAY_OF_MONTH -> RepeatCondition.WorkdayPositionInPeriod(
            period = WorkdayPeriod.MONTH,
            index = 1,
            fromEnd = true,
        )
        RepeatPresetId.FIRST_WORKDAY_OF_MONTH -> RepeatCondition.WorkdayPositionInPeriod(
            period = WorkdayPeriod.MONTH,
            index = 1,
            fromEnd = false,
        )
        RepeatPresetId.WORKDAY_WEDNESDAY -> RepeatCondition.WorkdayWithWeekday(
            target = DayKindFilter.SMART_WORKDAY,
            days = RepeatDays.of(DayOfWeek.WEDNESDAY),
            matchMode = WeekdayMatchMode.ON_DAY,
        )
        RepeatPresetId.ALTERNATING_WEEKS_BIG_SMALL -> RepeatCondition.AnyOf(
            listOf(
                RepeatCondition.DaysOfWeek(RepeatDays.WEEKDAYS),
                RepeatCondition.AllOf(
                    listOf(
                        RepeatCondition.WeekParity(WeekParityMode.ODD_WEEK),
                        RepeatCondition.DaysOfWeek(RepeatDays.of(DayOfWeek.SATURDAY)),
                    ),
                ),
            ),
        )
        RepeatPresetId.DAY_BEFORE_HOLIDAY -> RepeatCondition.DateOffset(
            offsetDays = 1,
            condition = RepeatCondition.HolidayState(HolidayMatcher.STATUTORY_OFF_DAY),
        )
        RepeatPresetId.LUNAR_FIRST_AND_FIFTEENTH -> RepeatCondition.LunarDateMatch(
            months = emptySet(),
            days = setOf(1, 15),
            includeLastDay = false,
            leapMode = LeapMonthMode.REGULAR_ONLY,
        )
    }

    fun globalStatementPreset(id: GlobalPresetId, defaultRuleName: String): GlobalStatement.IfThenElse = when (id) {
        GlobalPresetId.LAST_REST_DAY_DELAY_30_MATH -> GlobalStatement.IfThenElse(
            id = "preset-last-rest-delay",
            ruleName = defaultRuleName,
            priority = RulePriority.FORCE_OVERRIDE,
            condition = RepeatCondition.WorkdayStreakMatch(
                target = DayKindFilter.SMART_REST_DAY,
                position = StreakPosition.LAST_DAY,
            ),
            thenActions = listOf(
                GlobalStatement.Action(GlobalAction.ShiftMinutes(30), RulePriority.FORCE_OVERRIDE),
                GlobalStatement.Action(GlobalAction.OverrideDismissChallenge(DismissChallenge.MATH), RulePriority.FORCE_OVERRIDE),
            ),
        )
        GlobalPresetId.MAKEUP_WORKDAY_EARLY_10_RAMP -> GlobalStatement.IfThenElse(
            id = "preset-makeup-early",
            ruleName = defaultRuleName,
            priority = RulePriority.FORCE_OVERRIDE,
            condition = RepeatCondition.HolidayState(HolidayMatcher.MAKEUP_WORKDAY),
            thenActions = listOf(
                GlobalStatement.Action(GlobalAction.ShiftMinutes(-10), RulePriority.FORCE_OVERRIDE),
                GlobalStatement.Action(GlobalAction.OverrideVolumeRamp(30), RulePriority.IF_UNSET),
            ),
        )
        GlobalPresetId.SKIP_WORK_ALARMS_ON_HOLIDAY -> GlobalStatement.IfThenElse(
            id = "preset-skip-work-holiday",
            ruleName = defaultRuleName,
            priority = RulePriority.FORCE_OVERRIDE,
            condition = RepeatCondition.AllOf(
                listOf(
                    RepeatCondition.HolidayState(HolidayMatcher.STATUTORY_OFF_DAY),
                    RepeatCondition.AlarmLabelMatch(LabelMatchMode.CONTAINS, query = "上班", ignoreCase = true),
                ),
            ),
            thenActions = listOf(
                GlobalStatement.Action(GlobalAction.SkipToday, RulePriority.FORCE_OVERRIDE),
            ),
        )
    }
}
