package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.RepeatDaysOrder
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncError
import de.jeanlucmakiola.clockula.domain.repeat.CompareOp
import de.jeanlucmakiola.clockula.domain.repeat.DateMetricKind
import de.jeanlucmakiola.clockula.domain.repeat.DayKindFilter
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalStatement
import de.jeanlucmakiola.clockula.domain.repeat.HolidayMatcher
import de.jeanlucmakiola.clockula.domain.repeat.LabelMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.LeapMonthMode
import de.jeanlucmakiola.clockula.domain.repeat.LunarSpecialKind
import de.jeanlucmakiola.clockula.domain.repeat.MathOp
import de.jeanlucmakiola.clockula.domain.repeat.NumberExpr
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleSummary
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleSummaryOf
import de.jeanlucmakiola.clockula.domain.repeat.RulePriority
import de.jeanlucmakiola.clockula.domain.repeat.RuleValidationIssue
import de.jeanlucmakiola.clockula.domain.repeat.StreakPosition
import de.jeanlucmakiola.clockula.domain.repeat.TimeCompareOp
import de.jeanlucmakiola.clockula.domain.repeat.WeekParityMode
import de.jeanlucmakiola.clockula.domain.repeat.WeekdayMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.WorkdayPeriod
import de.jeanlucmakiola.clockula.ui.common.rememberLocale
import de.jeanlucmakiola.clockula.ui.common.rememberWeekStart
import de.jeanlucmakiola.clockula.ui.settings.ringtoneSummary
import java.time.format.TextStyle

@Composable
internal fun repeatRuleSummaryText(rule: RepeatRule): String {
    val locale = rememberLocale()
    return when (val summary = RepeatRuleSummaryOf.from(rule, rememberWeekStart())) {
        RepeatRuleSummary.Once -> stringResource(R.string.alarm_repeat_once)
        RepeatRuleSummary.EveryDay -> stringResource(R.string.alarm_repeat_every_day)
        RepeatRuleSummary.Weekdays -> stringResource(R.string.alarm_repeat_weekdays)
        RepeatRuleSummary.Weekends -> stringResource(R.string.alarm_repeat_weekends)
        RepeatRuleSummary.SmartWorkday -> stringResource(R.string.alarm_repeat_smart_workday)
        RepeatRuleSummary.SmartRestDay -> stringResource(R.string.alarm_repeat_smart_rest_day)
        is RepeatRuleSummary.SomeDays -> summary.days.joinToString(", ") {
            it.getDisplayName(TextStyle.SHORT, locale)
        }
        is RepeatRuleSummary.Custom -> stringResource(R.string.alarm_repeat_custom_rule, summary.nodeCount)
    }
}

@Composable
internal fun holidayMatcherLabel(matcher: HolidayMatcher): String = stringResource(
    when (matcher) {
        HolidayMatcher.WORKDAY -> R.string.holiday_matcher_workday
        HolidayMatcher.REST_DAY -> R.string.holiday_matcher_rest_day
        HolidayMatcher.SMART_WORKDAY -> R.string.holiday_matcher_smart_workday
        HolidayMatcher.SMART_REST_DAY -> R.string.holiday_matcher_smart_rest_day
        HolidayMatcher.STATUTORY_OFF_DAY -> R.string.holiday_matcher_statutory_off
        HolidayMatcher.MAKEUP_WORKDAY -> R.string.holiday_matcher_makeup_work
    },
)

@Composable
internal fun dayKindLabel(filter: DayKindFilter): String = stringResource(
    when (filter) {
        DayKindFilter.SMART_WORKDAY -> R.string.holiday_matcher_smart_workday
        DayKindFilter.SMART_REST_DAY -> R.string.holiday_matcher_smart_rest_day
    },
)

@Composable
internal fun holidaySourceLabel(source: HolidaySource?): String = stringResource(
    when (source) {
        HolidaySource.MANUAL -> R.string.holiday_source_manual
        HolidaySource.ONLINE_CACHE -> R.string.holiday_source_online
        HolidaySource.SYSTEM_CALENDAR -> R.string.holiday_source_calendar
        HolidaySource.BUILT_IN -> R.string.holiday_source_built_in
        null -> R.string.holiday_source_fallback
    },
)

@Composable
internal fun holidayKindLabel(kind: HolidayKind): String = stringResource(
    when (kind) {
        HolidayKind.OFF_DAY -> R.string.holiday_kind_off
        HolidayKind.WORK_DAY -> R.string.holiday_kind_work
    },
)

@Composable
internal fun holidaySyncErrorLabel(error: HolidaySyncError): String = stringResource(
    when (error) {
        HolidaySyncError.INVALID_URL -> R.string.holiday_err_invalid_url
        HolidaySyncError.NETWORK_ERROR -> R.string.holiday_err_network
        HolidaySyncError.INVALID_PAYLOAD -> R.string.holiday_err_invalid_payload
        HolidaySyncError.PERMISSION_DENIED -> R.string.holiday_err_permission
        HolidaySyncError.NO_CALENDAR_SELECTED -> R.string.holiday_err_no_calendar
        HolidaySyncError.DIRECT_BOOT_LOCKED -> R.string.holiday_err_locked
    },
)

@Composable
internal fun leapMonthModeLabel(mode: LeapMonthMode): String = stringResource(
    when (mode) {
        LeapMonthMode.REGULAR_ONLY -> R.string.block_lunar_leap_regular
        LeapMonthMode.LEAP_ONLY -> R.string.block_lunar_leap_only
        LeapMonthMode.BOTH -> R.string.block_lunar_leap_both
    },
)

@Composable
internal fun lunarSpecialLabel(kind: LunarSpecialKind): String = stringResource(
    when (kind) {
        LunarSpecialKind.NEW_YEARS_EVE -> R.string.lunar_special_eve
        LunarSpecialKind.SPRING_FESTIVAL -> R.string.lunar_special_spring
        LunarSpecialKind.LANTERN_FESTIVAL -> R.string.lunar_special_lantern
        LunarSpecialKind.DRAGON_BOAT -> R.string.lunar_special_dragon_boat
        LunarSpecialKind.QIXI -> R.string.lunar_special_qixi
        LunarSpecialKind.MID_AUTUMN -> R.string.lunar_special_mid_autumn
        LunarSpecialKind.DOUBLE_NINTH -> R.string.lunar_special_double_ninth
        LunarSpecialKind.LABA -> R.string.lunar_special_laba
    },
)

@Composable
internal fun solarTermLabel(term: SolarTerm): String = stringResource(
    when (term) {
        SolarTerm.MINOR_COLD -> R.string.solar_term_minor_cold
        SolarTerm.MAJOR_COLD -> R.string.solar_term_major_cold
        SolarTerm.START_OF_SPRING -> R.string.solar_term_start_of_spring
        SolarTerm.RAIN_WATER -> R.string.solar_term_rain_water
        SolarTerm.AWAKENING_INSECTS -> R.string.solar_term_awakening_insects
        SolarTerm.SPRING_EQUINOX -> R.string.solar_term_spring_equinox
        SolarTerm.PURE_BRIGHTNESS -> R.string.solar_term_pure_brightness
        SolarTerm.GRAIN_RAIN -> R.string.solar_term_grain_rain
        SolarTerm.START_OF_SUMMER -> R.string.solar_term_start_of_summer
        SolarTerm.GRAIN_BUDS -> R.string.solar_term_grain_buds
        SolarTerm.GRAIN_IN_EAR -> R.string.solar_term_grain_in_ear
        SolarTerm.SUMMER_SOLSTICE -> R.string.solar_term_summer_solstice
        SolarTerm.MINOR_HEAT -> R.string.solar_term_minor_heat
        SolarTerm.MAJOR_HEAT -> R.string.solar_term_major_heat
        SolarTerm.START_OF_AUTUMN -> R.string.solar_term_start_of_autumn
        SolarTerm.END_OF_HEAT -> R.string.solar_term_end_of_heat
        SolarTerm.WHITE_DEW -> R.string.solar_term_white_dew
        SolarTerm.AUTUMN_EQUINOX -> R.string.solar_term_autumn_equinox
        SolarTerm.COLD_DEW -> R.string.solar_term_cold_dew
        SolarTerm.FROST_DESCENT -> R.string.solar_term_frost_descent
        SolarTerm.START_OF_WINTER -> R.string.solar_term_start_of_winter
        SolarTerm.MINOR_SNOW -> R.string.solar_term_minor_snow
        SolarTerm.MAJOR_SNOW -> R.string.solar_term_major_snow
        SolarTerm.WINTER_SOLSTICE -> R.string.solar_term_winter_solstice
    },
)

@Composable
internal fun metricLabel(metric: DateMetricKind): String = stringResource(
    when (metric) {
        DateMetricKind.YEAR -> R.string.metric_year
        DateMetricKind.MONTH -> R.string.metric_month
        DateMetricKind.DAY_OF_MONTH -> R.string.metric_day_of_month
        DateMetricKind.DAY_OF_WEEK -> R.string.metric_day_of_week
        DateMetricKind.DAY_OF_YEAR -> R.string.metric_day_of_year
        DateMetricKind.DAYS_IN_MONTH -> R.string.metric_days_in_month
        DateMetricKind.ISO_WEEK_OF_YEAR -> R.string.metric_iso_week
        DateMetricKind.QUARTER -> R.string.metric_quarter
        DateMetricKind.STREAK_INDEX_FROM_START -> R.string.metric_streak_index_start
        DateMetricKind.STREAK_INDEX_FROM_END -> R.string.metric_streak_index_end
        DateMetricKind.STREAK_LENGTH -> R.string.metric_streak_length
        DateMetricKind.WORKDAY_INDEX_IN_WEEK -> R.string.metric_workday_week_idx
        DateMetricKind.WORKDAYS_IN_WEEK -> R.string.metric_workdays_in_week
        DateMetricKind.WORKDAY_INDEX_IN_MONTH -> R.string.metric_workday_month_idx
        DateMetricKind.WORKDAY_REVERSE_INDEX_IN_MONTH -> R.string.metric_workday_month_rev
        DateMetricKind.DAYS_UNTIL_NEXT_WORKDAY -> R.string.metric_days_next_workday
        DateMetricKind.DAYS_UNTIL_NEXT_REST_DAY -> R.string.metric_days_next_rest
        DateMetricKind.DAYS_UNTIL_NEXT_STATUTORY_OFF -> R.string.metric_days_next_holiday
        DateMetricKind.DAYS_UNTIL_NEXT_MAKEUP_WORK -> R.string.metric_days_next_makeup
        DateMetricKind.LUNAR_MONTH -> R.string.metric_lunar_month
        DateMetricKind.LUNAR_DAY -> R.string.metric_lunar_day
        DateMetricKind.ALARM_HOUR -> R.string.metric_alarm_hour
        DateMetricKind.ALARM_MINUTE -> R.string.metric_alarm_minute
    },
)

internal fun compareOpSymbol(op: CompareOp): String = when (op) {
    CompareOp.EQ -> "="
    CompareOp.NEQ -> "!="
    CompareOp.LT -> "<"
    CompareOp.LTE -> "<="
    CompareOp.GT -> ">"
    CompareOp.GTE -> ">="
}

internal fun mathOpSymbol(op: MathOp): String = when (op) {
    MathOp.ADD -> "+"
    MathOp.SUB -> "-"
    MathOp.MUL -> "*"
    MathOp.DIV -> "/"
    MathOp.MOD -> "mod"
    MathOp.MIN -> "min"
    MathOp.MAX -> "max"
}

@Composable
internal fun priorityLabel(priority: RulePriority): String = stringResource(
    when (priority) {
        RulePriority.FORCE_OVERRIDE -> R.string.global_priority_force
        RulePriority.IF_UNSET -> R.string.global_priority_if_unset
    },
)

@Composable
internal fun validationIssueLabel(issue: RuleValidationIssue): String = when (issue) {
    RuleValidationIssue.EmptyCondition -> stringResource(R.string.block_error_empty)
    RuleValidationIssue.MaxDepthExceeded -> stringResource(R.string.block_error_max_depth)
    RuleValidationIssue.MaxNodesExceeded -> stringResource(R.string.block_error_max_nodes)
    RuleValidationIssue.InvalidInterval -> stringResource(R.string.block_error_invalid_interval)
    RuleValidationIssue.InvalidDayOfMonth -> stringResource(R.string.block_error_invalid_day)
    RuleValidationIssue.InvalidShiftMinutes -> stringResource(R.string.block_error_invalid_shift)
    is RuleValidationIssue.UndeclaredVariable -> stringResource(R.string.block_error_undeclared_var, issue.name)
    is RuleValidationIssue.DuplicateVariable -> stringResource(R.string.block_error_duplicate_var, issue.name)
    RuleValidationIssue.AlarmSelectorInSingleRule -> stringResource(R.string.block_warn_alarm_selector_single)
    RuleValidationIssue.ContainsDisableAction -> stringResource(R.string.block_warn_contains_disable)
    RuleValidationIssue.NoUpcomingMatch -> stringResource(R.string.editor_repeat_preview_empty)
    is RuleValidationIssue.MissingHolidayYears ->
        stringResource(R.string.editor_repeat_missing_years, issue.years.joinToString(", "))
}

@Composable
internal fun numberExprLabel(expr: NumberExpr): String = when (expr) {
    is NumberExpr.Literal -> expr.value.toString()
    is NumberExpr.DateMetric -> metricLabel(expr.metric)
    is NumberExpr.BinaryOp -> "(${numberExprLabel(expr.left)} ${mathOpSymbol(expr.op)} ${numberExprLabel(expr.right)})"
    is NumberExpr.Abs -> "|${numberExprLabel(expr.expr)}|"
    is NumberExpr.VarNumberRead -> "\$${expr.name}"
    is NumberExpr.IfElseNumber -> stringResource(
        R.string.block_if_else_num_label,
        conditionLabel(expr.condition),
        numberExprLabel(expr.thenExpr),
        numberExprLabel(expr.elseExpr),
    )
}

@Composable
internal fun conditionLabel(condition: RepeatCondition): String {
    val locale = rememberLocale()
    val weekStart = rememberWeekStart()
    return when (condition) {
        is RepeatCondition.AllOf -> stringResource(R.string.block_and)
        is RepeatCondition.AnyOf -> stringResource(R.string.block_or)
        is RepeatCondition.Xor -> stringResource(R.string.block_xor)
        is RepeatCondition.AtLeastN -> stringResource(R.string.block_at_least_n, condition.n)
        is RepeatCondition.Not -> stringResource(R.string.block_not)
        is RepeatCondition.IfThenElse -> stringResource(R.string.block_if_then_else)
        is RepeatCondition.DateOffset -> stringResource(R.string.block_date_offset, condition.offsetDays)
        is RepeatCondition.DaysOfWeek -> {
            val days = RepeatDaysOrder.startingAt(weekStart)
                .filter { it in condition.days }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
            stringResource(R.string.block_days_of_week, days.ifEmpty { "-" })
        }
        is RepeatCondition.HolidayState ->
            stringResource(R.string.block_holiday_state, holidayMatcherLabel(condition.matcher))
        is RepeatCondition.WorkdayStreakMatch -> {
            val kind = dayKindLabel(condition.target)
            when (condition.position) {
                StreakPosition.FIRST_DAY -> stringResource(R.string.block_streak_first, kind)
                StreakPosition.LAST_DAY -> stringResource(R.string.block_streak_last, kind)
                StreakPosition.NTH_FROM_START -> stringResource(R.string.block_streak_nth_start, kind, condition.nth)
                StreakPosition.NTH_FROM_END -> stringResource(R.string.block_streak_nth_end, kind, condition.nth)
            }
        }
        is RepeatCondition.WorkdayPositionInPeriod -> {
            val period = stringResource(
                if (condition.period == WorkdayPeriod.WEEK) R.string.period_week else R.string.period_month,
            )
            if (condition.fromEnd) {
                stringResource(R.string.block_workday_period_rev, period, condition.index)
            } else {
                stringResource(R.string.block_workday_period_idx, period, condition.index)
            }
        }
        is RepeatCondition.WorkdayWithWeekday -> {
            val kind = dayKindLabel(condition.target)
            val days = RepeatDaysOrder.startingAt(weekStart)
                .filter { it in condition.days }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
            val mode = stringResource(
                if (condition.matchMode == WeekdayMatchMode.ON_DAY) {
                    R.string.weekday_match_on_day
                } else {
                    R.string.weekday_match_run_contains
                },
            )
            stringResource(R.string.block_workday_weekday, kind, mode, days.ifEmpty { "-" })
        }
        is RepeatCondition.WeekParity -> stringResource(
            if (condition.parity == WeekParityMode.ODD_WEEK) R.string.block_odd_week else R.string.block_even_week,
        )
        is RepeatCondition.QuarterOfYear ->
            stringResource(R.string.block_quarter, condition.quarters.sorted().joinToString(", ") { "Q$it" })
        RepeatCondition.LeapYear -> stringResource(R.string.block_leap_year)
        is RepeatCondition.DayOfYearRange ->
            stringResource(R.string.block_day_of_year_range, condition.startDay, condition.endDay)
        is RepeatCondition.MonthDaysFromEnd ->
            stringResource(R.string.block_month_days_from_end, condition.offsets.sorted().joinToString(", "))
        is RepeatCondition.YearlyDate ->
            stringResource(R.string.block_yearly_date, condition.month, condition.day)
        is RepeatCondition.EveryNDays ->
            stringResource(R.string.block_every_n_days, condition.anchor.toString(), condition.interval)
        is RepeatCondition.EveryNWeeks -> {
            val days = RepeatDaysOrder.startingAt(weekStart)
                .filter { it in condition.days }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
            stringResource(
                R.string.block_every_n_weeks,
                condition.anchor.toString(),
                condition.interval,
                days.ifEmpty { "-" },
            )
        }
        is RepeatCondition.EveryNMonths ->
            stringResource(
                R.string.block_every_n_months,
                condition.anchor.toString(),
                condition.interval,
                condition.dayOfMonth,
            )
        is RepeatCondition.DaysOfMonth -> {
            val parts = buildList {
                addAll(condition.days.sorted().map { it.toString() })
                if (condition.includeLastDay) add(stringResource(R.string.block_last_day_of_month))
            }
            stringResource(R.string.block_days_of_month, parts.joinToString(", ").ifEmpty { "-" })
        }
        is RepeatCondition.NthWeekdayOfMonth -> {
            val dow = condition.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            if (condition.ordinal == -1) {
                stringResource(R.string.block_last_weekday, dow)
            } else {
                stringResource(R.string.block_nth_weekday, condition.ordinal, dow)
            }
        }
        is RepeatCondition.ExactDates ->
            stringResource(
                R.string.block_exact_dates,
                condition.dates.sorted().joinToString(", ") { it.toString() }.ifEmpty { "-" },
            )
        is RepeatCondition.DateRange ->
            stringResource(R.string.block_date_range, condition.start.toString(), condition.end.toString())
        is RepeatCondition.MonthsOfYear ->
            stringResource(
                R.string.block_months_of_year,
                condition.months.sorted().joinToString(", ").ifEmpty { "-" },
            )
        is RepeatCondition.LunarDateMatch -> {
            val months = if (condition.months.isEmpty()) {
                stringResource(R.string.block_lunar_any_month)
            } else {
                condition.months.sorted().joinToString(", ")
            }
            val days = buildList {
                addAll(condition.days.sorted().map { it.toString() })
                if (condition.includeLastDay) add(stringResource(R.string.block_lunar_last_day))
            }.joinToString(", ").ifEmpty { "-" }
            stringResource(
                R.string.block_lunar_date,
                months,
                days,
                leapMonthModeLabel(condition.leapMode),
            )
        }
        is RepeatCondition.LunarSpecialDay -> lunarSpecialLabel(condition.kind)
        is RepeatCondition.SolarTermMatch -> {
            val names = condition.terms.map { solarTermLabel(it) }.joinToString(", ").ifEmpty { "-" }
            stringResource(R.string.block_solar_term, names)
        }
        is RepeatCondition.SolarTermOffset ->
            stringResource(R.string.block_solar_term_offset, solarTermLabel(condition.term), condition.offsetDays)
        is RepeatCondition.CompareNumbers ->
            "${numberExprLabel(condition.left)} ${compareOpSymbol(condition.op)} ${numberExprLabel(condition.right)}"
        is RepeatCondition.VarBoolRead -> stringResource(R.string.block_var_bool_read, condition.name)
        is RepeatCondition.AlarmTimeCompare -> {
            val start = "%02d:%02d".format(condition.start.hour, condition.start.minute)
            val end = condition.end?.let { "%02d:%02d".format(it.hour, it.minute) } ?: start
            when (condition.op) {
                TimeCompareOp.BEFORE -> stringResource(R.string.block_alarm_time_before, start)
                TimeCompareOp.AFTER -> stringResource(R.string.block_alarm_time_after, start)
                TimeCompareOp.AT_OR_BEFORE -> stringResource(R.string.block_alarm_time_lte, start)
                TimeCompareOp.AT_OR_AFTER -> stringResource(R.string.block_alarm_time_gte, start)
                TimeCompareOp.BETWEEN -> stringResource(R.string.block_alarm_time_between, start, end)
            }
        }
        is RepeatCondition.AlarmLabelMatch -> {
            val mode = stringResource(
                when (condition.mode) {
                    LabelMatchMode.CONTAINS -> R.string.label_match_contains
                    LabelMatchMode.STARTS_WITH -> R.string.label_match_starts
                    LabelMatchMode.ENDS_WITH -> R.string.label_match_ends
                    LabelMatchMode.EQUALS -> R.string.label_match_equals
                },
            )
            stringResource(R.string.block_alarm_label_match, mode, condition.query)
        }
        is RepeatCondition.AlarmKindMatch -> stringResource(
            if (condition.repeatingOnly) R.string.block_alarm_kind_repeating else R.string.block_alarm_kind_once,
        )
        is RepeatCondition.AlarmIdMatch ->
            stringResource(R.string.block_alarm_ids, condition.alarmIds.sorted().joinToString(", "))
    }
}

@Composable
internal fun globalActionLabel(action: GlobalAction): String = when (action) {
    GlobalAction.SkipToday -> stringResource(R.string.global_action_skip_today)
    GlobalAction.MuteOnly -> stringResource(R.string.global_action_mute_only)
    is GlobalAction.ShiftMinutes -> stringResource(R.string.global_action_shift_minutes, action.deltaMinutes)
    is GlobalAction.DisableUntilReenabled -> stringResource(R.string.global_action_disable_alarm)
    is GlobalAction.OverrideLabel -> stringResource(R.string.global_action_override_label, action.label)
    is GlobalAction.OverrideVibrate -> stringResource(
        if (action.enabled) R.string.global_action_vibrate_on else R.string.global_action_vibrate_off,
    )
    is GlobalAction.OverrideVolumeRamp -> stringResource(R.string.global_action_ramp_seconds, action.seconds)
    is GlobalAction.OverrideSnoozeMinutes -> stringResource(R.string.global_action_snooze_minutes, action.minutes)
    is GlobalAction.OverrideSnoozeLimit -> stringResource(R.string.global_action_snooze_limit, action.limit)
    is GlobalAction.OverrideDismissChallenge -> stringResource(
        R.string.global_action_challenge,
        challengeText(action.challenge),
    )
    is GlobalAction.OverrideRingtone -> stringResource(
        R.string.global_action_ringtone,
        ringtoneSummary(action.uri),
    )
    is GlobalAction.OverrideSilenceAfter -> stringResource(R.string.global_action_silence_after, action.minutes)
    is GlobalAction.OverrideVolumeButtons -> stringResource(
        R.string.global_action_volume_buttons,
        action.action.name,
    )
    GlobalAction.StopMatching -> stringResource(R.string.global_action_stop_matching)
}

@Composable
internal fun formatExpressionTree(condition: RepeatCondition, indent: Int = 0): String {
    val prefix = "  ".repeat(indent)
    return when (condition) {
        is RepeatCondition.AllOf -> formatGroup(prefix, stringResource(R.string.block_and), condition.children, indent)
        is RepeatCondition.AnyOf -> formatGroup(prefix, stringResource(R.string.block_or), condition.children, indent)
        is RepeatCondition.Xor -> formatGroup(prefix, stringResource(R.string.block_xor), condition.children, indent)
        is RepeatCondition.AtLeastN -> formatGroup(
            prefix,
            stringResource(R.string.block_at_least_n, condition.n),
            condition.children,
            indent,
        )
        is RepeatCondition.Not ->
            prefix + stringResource(R.string.block_not) + "\n" + formatExpressionTree(condition.child, indent + 1)
        is RepeatCondition.DateOffset ->
            prefix + stringResource(R.string.block_date_offset, condition.offsetDays) + "\n" +
                formatExpressionTree(condition.condition, indent + 1)
        is RepeatCondition.IfThenElse ->
            "$prefix${stringResource(R.string.block_if_then_else)}\n" +
                formatExpressionTree(condition.condition, indent + 1) + "\n" +
                "$prefix  ->\n" + formatExpressionTree(condition.thenBranch, indent + 1) + "\n" +
                "$prefix  else\n" + formatExpressionTree(condition.elseBranch, indent + 1)
        else -> prefix + "- " + conditionLabel(condition)
    }
}

@Composable
private fun formatGroup(prefix: String, headLabel: String, children: List<RepeatCondition>, indent: Int): String {
    val head = prefix + headLabel
    if (children.isEmpty()) {
        return "$head\n$prefix  - ${stringResource(R.string.block_editor_empty_container)}"
    }
    val sb = StringBuilder(head)
    for (child in children) {
        sb.append('\n').append(formatExpressionTree(child, indent + 1))
    }
    return sb.toString()
}

@Composable
internal fun formatGlobalProgramExpression(statements: List<GlobalStatement>, indent: Int = 0): String {
    val prefix = "  ".repeat(indent)
    val sb = StringBuilder()
    statements.forEach { stmt ->
        if (sb.isNotEmpty()) sb.append('\n')
        when (stmt) {
            is GlobalStatement.SetBoolVar ->
                sb.append("$prefix${stmt.name} := (${conditionLabel(stmt.value)})")
            is GlobalStatement.SetNumberVar ->
                sb.append("$prefix${stmt.name} := ${numberExprLabel(stmt.value)}")
            is GlobalStatement.ChangeNumberVar ->
                sb.append("$prefix${stmt.name} += ${numberExprLabel(stmt.delta)}")
            is GlobalStatement.IfThenElse -> {
                val name = stmt.ruleName.ifBlank { stringResource(R.string.global_rule_unnamed) }
                sb.append("$prefix[$name | ${priorityLabel(stmt.priority)}]\n")
                sb.append("$prefix  IF ${conditionLabel(stmt.condition)}\n")
                if (stmt.thenActions.isNotEmpty()) {
                    sb.append(formatGlobalProgramExpression(stmt.thenActions, indent + 2))
                }
                if (stmt.elseActions.isNotEmpty()) {
                    sb.append("\n$prefix  ELSE\n")
                    sb.append(formatGlobalProgramExpression(stmt.elseActions, indent + 2))
                }
            }
            is GlobalStatement.Action ->
                sb.append("$prefix* ${globalActionLabel(stmt.effect)} [${priorityLabel(stmt.priority)}]")
        }
    }
    return sb.toString()
}
