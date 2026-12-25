package de.jeanlucmakiola.clockula.domain.repeat

import de.jeanlucmakiola.clockula.domain.calendar.ChineseLunarCalendar
import de.jeanlucmakiola.clockula.domain.holiday.DayStreakAnalyzer
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 纯 JVM 重复规则求值器：判断给定本地公历日期（及可选闹钟上下文/变量表）是否满足
 * [RepeatRule] / [RepeatCondition] / [NumberExpr]，并支持沙盒跟踪输出。
 */
object RepeatRuleEvaluator {

    internal class EvalState(
        val boolVars: MutableMap<String, Boolean> = HashMap(),
        val numberVars: MutableMap<String, Int> = HashMap(),
        val traceEntries: MutableList<TraceNodeEntry>? = null,
    )

    fun matches(
        rule: RepeatRule,
        date: LocalDate,
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
    ): Boolean = matches(
        rule = rule,
        context = AlarmEvaluationContext(date = date, holidays = holidays),
    )

    fun matches(
        rule: RepeatRule,
        context: AlarmEvaluationContext,
    ): Boolean = when (rule) {
        // 单次闹钟本身每天都是候选（由调度引擎响铃后关闭），符合 AlarmOccurrences 既有语义。
        RepeatRule.Once -> true
        is RepeatRule.Weekly -> !rule.days.isRepeating || context.date.dayOfWeek in rule.days
        RepeatRule.SmartWorkday -> context.streakAnalyzer.statusOf(context.date).isWorkday
        RepeatRule.SmartRestDay -> !context.streakAnalyzer.statusOf(context.date).isWorkday
        is RepeatRule.Custom -> {
            val state = initEvalState(rule.variables, trace = false)
            matchesCondition(rule.root, context, state, depth = 0, path = "0")
        }
    }

    /** 供沙盒测试器使用：返回匹配布尔值及每个积木节点的实时求值跟踪。 */
    fun evaluateWithTrace(
        rule: RepeatRule.Custom,
        context: AlarmEvaluationContext,
    ): Pair<Boolean, RuleEvalTrace> {
        val state = initEvalState(rule.variables, trace = true)
        val matched = matchesCondition(rule.root, context, state, depth = 0, path = "0")
        val trace = RuleEvalTrace(
            entries = state.traceEntries.orEmpty(),
            finalBoolVars = state.boolVars.toMap(),
            finalNumberVars = state.numberVars.toMap(),
            matchedRuleNames = emptyList(),
        )
        return matched to trace
    }

    fun matchesCondition(
        condition: RepeatCondition,
        date: LocalDate,
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
        depth: Int = 0,
    ): Boolean = matchesCondition(
        condition = condition,
        context = AlarmEvaluationContext(date = date, holidays = holidays),
        state = EvalState(),
        depth = depth,
        path = "0",
    )

    internal fun initEvalState(variables: List<AlarmVariableDecl>, trace: Boolean): EvalState {
        val bools = HashMap<String, Boolean>()
        val nums = HashMap<String, Int>()
        for (decl in variables) {
            when (decl.type) {
                VariableType.BOOLEAN -> bools[decl.name] = decl.initialBool
                VariableType.NUMBER -> nums[decl.name] = decl.initialNumber
            }
        }
        return EvalState(
            boolVars = bools,
            numberVars = nums,
            traceEntries = if (trace) ArrayList() else null,
        )
    }

    internal fun matchesCondition(
        condition: RepeatCondition,
        context: AlarmEvaluationContext,
        state: EvalState,
        depth: Int,
        path: String,
    ): Boolean {
        if (depth > RepeatRuleLimits.MAX_DEPTH) {
            state.traceEntries?.add(TraceNodeEntry(path = path, boolResult = false, note = "MAX_DEPTH"))
            return false
        }
        val date = context.date
        val result = when (condition) {
            is RepeatCondition.AllOf ->
                condition.children.isNotEmpty() &&
                    condition.children.mapIndexed { idx, child ->
                        matchesCondition(child, context, state, depth + 1, "$path.$idx")
                    }.all { it }

            is RepeatCondition.AnyOf -> {
                var any = false
                condition.children.forEachIndexed { idx, child ->
                    val r = matchesCondition(child, context, state, depth + 1, "$path.$idx")
                    if (r) any = true
                }
                any
            }

            is RepeatCondition.Xor -> {
                var trueCount = 0
                condition.children.forEachIndexed { idx, child ->
                    if (matchesCondition(child, context, state, depth + 1, "$path.$idx")) trueCount += 1
                }
                trueCount == 1
            }

            is RepeatCondition.AtLeastN -> {
                if (condition.n <= 0) {
                    true
                } else {
                    var trueCount = 0
                    condition.children.forEachIndexed { idx, child ->
                        if (matchesCondition(child, context, state, depth + 1, "$path.$idx")) trueCount += 1
                    }
                    trueCount >= condition.n
                }
            }

            is RepeatCondition.Not ->
                !matchesCondition(condition.child, context, state, depth + 1, "$path.0")

            is RepeatCondition.IfThenElse -> {
                val cond = matchesCondition(condition.condition, context, state, depth + 1, "$path.c")
                if (cond) {
                    val r = matchesCondition(condition.thenBranch, context, state, depth + 1, "$path.t")
                    state.traceEntries?.add(TraceNodeEntry(path = "$path.e", skipped = true))
                    r
                } else {
                    state.traceEntries?.add(TraceNodeEntry(path = "$path.t", skipped = true))
                    matchesCondition(condition.elseBranch, context, state, depth + 1, "$path.e")
                }
            }

            is RepeatCondition.DateOffset -> {
                val offset = condition.offsetDays.coerceIn(-RepeatRuleLimits.MAX_DATE_OFFSET, RepeatRuleLimits.MAX_DATE_OFFSET)
                val shifted = context.copy(date = date.plusDays(offset.toLong()))
                matchesCondition(condition.condition, shifted, state, depth + 1, "$path.0")
            }

            is RepeatCondition.DaysOfWeek ->
                condition.days.isRepeating && date.dayOfWeek in condition.days

            is RepeatCondition.HolidayState -> matchesHoliday(condition.matcher, date, context.streakAnalyzer)

            is RepeatCondition.WorkdayStreakMatch -> matchesStreak(condition, context.streakAnalyzer, date)

            is RepeatCondition.WorkdayPositionInPeriod -> matchesWorkdayInPeriod(condition, context.streakAnalyzer, date)

            is RepeatCondition.WorkdayWithWeekday -> matchesWorkdayWithWeekday(condition, context.streakAnalyzer, date)

            is RepeatCondition.WeekParity -> {
                val week = date.get(WeekFields.ISO.weekOfWeekBasedYear())
                when (condition.parity) {
                    WeekParityMode.ODD_WEEK -> week % 2 == 1
                    WeekParityMode.EVEN_WEEK -> week % 2 == 0
                }
            }

            is RepeatCondition.QuarterOfYear -> {
                val quarter = (date.monthValue - 1) / 3 + 1
                quarter in condition.quarters
            }

            RepeatCondition.LeapYear -> date.isLeapYear

            is RepeatCondition.DayOfYearRange -> {
                val low = min(condition.startDay, condition.endDay).coerceIn(1, 366)
                val high = max(condition.startDay, condition.endDay).coerceIn(1, 366)
                date.dayOfYear in low..high
            }

            is RepeatCondition.MonthDaysFromEnd -> {
                val offsetFromEnd = date.lengthOfMonth() - date.dayOfMonth + 1
                offsetFromEnd in condition.offsets
            }

            is RepeatCondition.YearlyDate ->
                date.monthValue == condition.month && date.dayOfMonth == condition.day

            is RepeatCondition.EveryNDays -> {
                if (condition.interval < 1) false
                else {
                    val diff = ChronoUnit.DAYS.between(condition.anchor, date)
                    diff >= 0 && diff % condition.interval == 0L
                }
            }

            is RepeatCondition.EveryNWeeks -> {
                if (condition.interval < 1 || !condition.days.isRepeating || date.dayOfWeek !in condition.days) {
                    false
                } else {
                    val anchorMonday = condition.anchor.with(DayOfWeek.MONDAY)
                    val dateMonday = date.with(DayOfWeek.MONDAY)
                    val weeks = ChronoUnit.WEEKS.between(anchorMonday, dateMonday)
                    weeks >= 0 && weeks % condition.interval == 0L
                }
            }

            is RepeatCondition.EveryNMonths -> {
                if (condition.interval < 1 || condition.dayOfMonth !in 1..31) false
                else {
                    val months = (date.year - condition.anchor.year) * 12L + (date.monthValue - condition.anchor.monthValue)
                    months >= 0 && months % condition.interval == 0L && date.dayOfMonth == condition.dayOfMonth
                }
            }

            is RepeatCondition.DaysOfMonth -> {
                val isLast = date.dayOfMonth == date.lengthOfMonth()
                date.dayOfMonth in condition.days || (condition.includeLastDay && isLast)
            }

            is RepeatCondition.NthWeekdayOfMonth -> matchesNthWeekday(condition, date)

            is RepeatCondition.ExactDates -> date in condition.dates

            is RepeatCondition.DateRange -> {
                val start = if (condition.end.isBefore(condition.start)) condition.end else condition.start
                val end = if (condition.end.isBefore(condition.start)) condition.start else condition.end
                !date.isBefore(start) && !date.isAfter(end)
            }

            is RepeatCondition.MonthsOfYear -> date.monthValue in condition.months

            is RepeatCondition.LunarDateMatch -> matchesLunar(condition, date)

            is RepeatCondition.LunarSpecialDay -> matchesLunarSpecial(condition.kind, date)

            is RepeatCondition.SolarTermMatch -> {
                if (condition.terms.isEmpty()) false
                else {
                    val term = ChineseLunarCalendar.solarTermOn(date)
                    term != null && term in condition.terms
                }
            }

            is RepeatCondition.SolarTermOffset -> {
                val offset = condition.offsetDays.coerceIn(
                    -RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET,
                    RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET,
                )
                val targetDate = date.minusDays(offset.toLong())
                ChineseLunarCalendar.solarTermOn(targetDate) == condition.term
            }

            is RepeatCondition.CompareNumbers -> {
                val left = evaluateNumber(condition.left, context, state, depth + 1, "$path.l")
                val right = evaluateNumber(condition.right, context, state, depth + 1, "$path.r")
                when (condition.op) {
                    CompareOp.EQ -> left == right
                    CompareOp.NEQ -> left != right
                    CompareOp.LT -> left < right
                    CompareOp.LTE -> left <= right
                    CompareOp.GT -> left > right
                    CompareOp.GTE -> left >= right
                }
            }

            is RepeatCondition.VarBoolRead -> state.boolVars[condition.name] ?: false

            is RepeatCondition.AlarmTimeCompare -> {
                val alarm = context.alarm ?: return false
                val mins = alarm.time.minutesOfDay
                val start = condition.start.minutesOfDay
                val end = condition.end?.minutesOfDay ?: start
                when (condition.op) {
                    TimeCompareOp.BEFORE -> mins < start
                    TimeCompareOp.AFTER -> mins > start
                    TimeCompareOp.AT_OR_BEFORE -> mins <= start
                    TimeCompareOp.AT_OR_AFTER -> mins >= start
                    TimeCompareOp.BETWEEN -> {
                        if (start <= end) mins in start..end else (mins >= start || mins <= end)
                    }
                }
            }

            is RepeatCondition.AlarmLabelMatch -> {
                val alarm = context.alarm ?: return false
                if (condition.query.isEmpty()) return false
                when (condition.mode) {
                    LabelMatchMode.CONTAINS -> alarm.label.contains(condition.query, ignoreCase = condition.ignoreCase)
                    LabelMatchMode.STARTS_WITH -> alarm.label.startsWith(condition.query, ignoreCase = condition.ignoreCase)
                    LabelMatchMode.ENDS_WITH -> alarm.label.endsWith(condition.query, ignoreCase = condition.ignoreCase)
                    LabelMatchMode.EQUALS -> alarm.label.equals(condition.query, ignoreCase = condition.ignoreCase)
                }
            }

            is RepeatCondition.AlarmKindMatch -> {
                val alarm = context.alarm ?: return false
                if (condition.repeatingOnly) alarm.isRepeating else !alarm.isRepeating
            }

            is RepeatCondition.AlarmIdMatch -> {
                val alarm = context.alarm ?: return false
                alarm.id in condition.alarmIds
            }
        }
        state.traceEntries?.add(TraceNodeEntry(path = path, boolResult = result))
        return result
    }

    internal fun evaluateNumber(
        expr: NumberExpr,
        context: AlarmEvaluationContext,
        state: EvalState,
        depth: Int,
        path: String,
    ): Int {
        if (depth > RepeatRuleLimits.MAX_DEPTH + 4) {
            state.traceEntries?.add(TraceNodeEntry(path = path, numberResult = 0, note = "MAX_DEPTH"))
            return 0
        }
        val date = context.date
        val value = when (expr) {
            is NumberExpr.Literal -> expr.value

            is NumberExpr.DateMetric -> {
                val stats = context.streakAnalyzer.analyze(date)
                when (expr.metric) {
                    DateMetricKind.YEAR -> date.year
                    DateMetricKind.MONTH -> date.monthValue
                    DateMetricKind.DAY_OF_MONTH -> date.dayOfMonth
                    DateMetricKind.DAY_OF_WEEK -> date.dayOfWeek.value
                    DateMetricKind.DAY_OF_YEAR -> date.dayOfYear
                    DateMetricKind.DAYS_IN_MONTH -> date.lengthOfMonth()
                    DateMetricKind.ISO_WEEK_OF_YEAR -> date.get(WeekFields.ISO.weekOfWeekBasedYear())
                    DateMetricKind.QUARTER -> (date.monthValue - 1) / 3 + 1
                    DateMetricKind.STREAK_INDEX_FROM_START -> stats.runIndexFromStart
                    DateMetricKind.STREAK_INDEX_FROM_END -> stats.runIndexFromEnd
                    DateMetricKind.STREAK_LENGTH -> stats.runLength
                    DateMetricKind.WORKDAY_INDEX_IN_WEEK -> stats.workdayIndexInWeek
                    DateMetricKind.WORKDAYS_IN_WEEK -> stats.workdaysInWeek
                    DateMetricKind.WORKDAY_INDEX_IN_MONTH -> stats.workdayIndexInMonth
                    DateMetricKind.WORKDAY_REVERSE_INDEX_IN_MONTH -> stats.workdayReverseIndexInMonth
                    DateMetricKind.DAYS_UNTIL_NEXT_WORKDAY -> stats.daysUntilNextWorkday
                    DateMetricKind.DAYS_UNTIL_NEXT_REST_DAY -> stats.daysUntilNextRestDay
                    DateMetricKind.DAYS_UNTIL_NEXT_STATUTORY_OFF -> stats.daysUntilNextStatutoryOff
                    DateMetricKind.DAYS_UNTIL_NEXT_MAKEUP_WORK -> stats.daysUntilNextMakeupWork
                    DateMetricKind.LUNAR_MONTH -> ChineseLunarCalendar.toLunar(date)?.month ?: 0
                    DateMetricKind.LUNAR_DAY -> ChineseLunarCalendar.toLunar(date)?.day ?: 0
                    DateMetricKind.ALARM_HOUR -> context.alarm?.time?.hour ?: 0
                    DateMetricKind.ALARM_MINUTE -> context.alarm?.time?.minute ?: 0
                }
            }

            is NumberExpr.BinaryOp -> {
                val l = evaluateNumber(expr.left, context, state, depth + 1, "$path.l")
                val r = evaluateNumber(expr.right, context, state, depth + 1, "$path.r")
                when (expr.op) {
                    MathOp.ADD -> safeAdd(l, r)
                    MathOp.SUB -> safeSub(l, r)
                    MathOp.MUL -> safeMul(l, r)
                    MathOp.DIV -> if (r == 0) 0 else l / r
                    MathOp.MOD -> if (r == 0) 0 else ((l % r) + abs(r)) % abs(r)
                    MathOp.MIN -> min(l, r)
                    MathOp.MAX -> max(l, r)
                }
            }

            is NumberExpr.Abs -> {
                val v = evaluateNumber(expr.expr, context, state, depth + 1, "$path.0")
                if (v == Int.MIN_VALUE) Int.MAX_VALUE else abs(v)
            }

            is NumberExpr.VarNumberRead -> state.numberVars[expr.name] ?: 0

            is NumberExpr.IfElseNumber -> {
                val cond = matchesCondition(expr.condition, context, state, depth + 1, "$path.c")
                if (cond) {
                    evaluateNumber(expr.thenExpr, context, state, depth + 1, "$path.t")
                } else {
                    evaluateNumber(expr.elseExpr, context, state, depth + 1, "$path.e")
                }
            }
        }
        state.traceEntries?.add(TraceNodeEntry(path = path, numberResult = value))
        return value
    }

    private fun safeAdd(a: Int, b: Int): Int =
        (a.toLong() + b.toLong()).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()

    private fun safeSub(a: Int, b: Int): Int =
        (a.toLong() - b.toLong()).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()

    private fun safeMul(a: Int, b: Int): Int =
        (a.toLong() * b.toLong()).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()

    private fun matchesHoliday(
        matcher: HolidayMatcher,
        date: LocalDate,
        analyzer: DayStreakAnalyzer,
    ): Boolean {
        val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
        return when (matcher) {
            HolidayMatcher.WORKDAY -> !weekend
            HolidayMatcher.REST_DAY -> weekend
            HolidayMatcher.SMART_WORKDAY -> analyzer.statusOf(date).isWorkday
            HolidayMatcher.SMART_REST_DAY -> !analyzer.statusOf(date).isWorkday
            HolidayMatcher.STATUTORY_OFF_DAY -> analyzer.statusOf(date).isStatutoryOffDay
            HolidayMatcher.MAKEUP_WORKDAY -> analyzer.statusOf(date).isMakeupWorkday
        }
    }

    private fun matchesStreak(
        condition: RepeatCondition.WorkdayStreakMatch,
        analyzer: DayStreakAnalyzer,
        date: LocalDate,
    ): Boolean {
        val stats = analyzer.analyze(date)
        val kindMatches = when (condition.target) {
            DayKindFilter.SMART_WORKDAY -> stats.status.isWorkday
            DayKindFilter.SMART_REST_DAY -> !stats.status.isWorkday
        }
        if (!kindMatches) return false
        return when (condition.position) {
            StreakPosition.FIRST_DAY -> stats.isFirstDayOfRun
            StreakPosition.LAST_DAY -> stats.isLastDayOfRun
            StreakPosition.NTH_FROM_START -> condition.nth >= 1 && stats.runIndexFromStart == condition.nth
            StreakPosition.NTH_FROM_END -> condition.nth >= 1 && stats.runIndexFromEnd == condition.nth
        }
    }

    private fun matchesWorkdayInPeriod(
        condition: RepeatCondition.WorkdayPositionInPeriod,
        analyzer: DayStreakAnalyzer,
        date: LocalDate,
    ): Boolean {
        val stats = analyzer.analyze(date)
        if (!stats.status.isWorkday || condition.index < 1) return false
        return when (condition.period) {
            WorkdayPeriod.WEEK -> if (condition.fromEnd) {
                stats.workdaysInWeek - stats.workdayIndexInWeek + 1 == condition.index
            } else {
                stats.workdayIndexInWeek == condition.index
            }
            WorkdayPeriod.MONTH -> if (condition.fromEnd) {
                stats.workdayReverseIndexInMonth == condition.index
            } else {
                stats.workdayIndexInMonth == condition.index
            }
        }
    }

    private fun matchesWorkdayWithWeekday(
        condition: RepeatCondition.WorkdayWithWeekday,
        analyzer: DayStreakAnalyzer,
        date: LocalDate,
    ): Boolean {
        if (!condition.days.isRepeating) return false
        val stats = analyzer.analyze(date)
        val kindMatches = when (condition.target) {
            DayKindFilter.SMART_WORKDAY -> stats.status.isWorkday
            DayKindFilter.SMART_REST_DAY -> !stats.status.isWorkday
        }
        if (!kindMatches) return false
        return when (condition.matchMode) {
            WeekdayMatchMode.ON_DAY -> date.dayOfWeek in condition.days
            WeekdayMatchMode.RUN_CONTAINS -> (stats.runWeekdaysMask and condition.days.mask) != 0
        }
    }

    private fun matchesNthWeekday(condition: RepeatCondition.NthWeekdayOfMonth, date: LocalDate): Boolean {
        if (date.dayOfWeek != condition.dayOfWeek) return false
        return when (condition.ordinal) {
            -1 -> date.plusDays(7).month != date.month
            in 1..5 -> ((date.dayOfMonth - 1) / 7 + 1) == condition.ordinal
            else -> false
        }
    }

    private fun matchesLunar(condition: RepeatCondition.LunarDateMatch, date: LocalDate): Boolean {
        if (condition.days.isEmpty() && !condition.includeLastDay) return false
        val lunar = ChineseLunarCalendar.toLunar(date) ?: return false
        val monthMatches = condition.months.isEmpty() || lunar.month in condition.months
        if (!monthMatches) return false
        val leapMatches = when (condition.leapMode) {
            LeapMonthMode.REGULAR_ONLY -> !lunar.isLeapMonth
            LeapMonthMode.LEAP_ONLY -> lunar.isLeapMonth
            LeapMonthMode.BOTH -> true
        }
        if (!leapMatches) return false
        return lunar.day in condition.days || (condition.includeLastDay && lunar.isLastDayOfMonth)
    }

    private fun matchesLunarSpecial(kind: LunarSpecialKind, date: LocalDate): Boolean {
        if (kind == LunarSpecialKind.NEW_YEARS_EVE) {
            val tomorrow = ChineseLunarCalendar.toLunar(date.plusDays(1)) ?: return false
            return !tomorrow.isLeapMonth && tomorrow.month == 1 && tomorrow.day == 1
        }
        val lunar = ChineseLunarCalendar.toLunar(date) ?: return false
        if (lunar.isLeapMonth) return false
        return when (kind) {
            LunarSpecialKind.SPRING_FESTIVAL -> lunar.month == 1 && lunar.day == 1
            LunarSpecialKind.LANTERN_FESTIVAL -> lunar.month == 1 && lunar.day == 15
            LunarSpecialKind.DRAGON_BOAT -> lunar.month == 5 && lunar.day == 5
            LunarSpecialKind.QIXI -> lunar.month == 7 && lunar.day == 7
            LunarSpecialKind.MID_AUTUMN -> lunar.month == 8 && lunar.day == 15
            LunarSpecialKind.DOUBLE_NINTH -> lunar.month == 9 && lunar.day == 9
            LunarSpecialKind.LABA -> lunar.month == 12 && lunar.day == 8
            LunarSpecialKind.NEW_YEARS_EVE -> false
        }
    }

    /** 判断某规则是否依赖节假日数据（用于缺失覆盖年份提示）。 */
    fun usesHolidayData(rule: RepeatRule): Boolean = when (rule) {
        RepeatRule.SmartWorkday, RepeatRule.SmartRestDay -> true
        RepeatRule.Once, is RepeatRule.Weekly -> false
        is RepeatRule.Custom -> conditionUsesHolidayData(rule.root)
    }

    fun conditionUsesHolidayData(condition: RepeatCondition): Boolean = when (condition) {
        is RepeatCondition.AllOf -> condition.children.any(::conditionUsesHolidayData)
        is RepeatCondition.AnyOf -> condition.children.any(::conditionUsesHolidayData)
        is RepeatCondition.Xor -> condition.children.any(::conditionUsesHolidayData)
        is RepeatCondition.AtLeastN -> condition.children.any(::conditionUsesHolidayData)
        is RepeatCondition.Not -> conditionUsesHolidayData(condition.child)
        is RepeatCondition.IfThenElse -> conditionUsesHolidayData(condition.condition) ||
            conditionUsesHolidayData(condition.thenBranch) ||
            conditionUsesHolidayData(condition.elseBranch)
        is RepeatCondition.DateOffset -> conditionUsesHolidayData(condition.condition)
        is RepeatCondition.HolidayState -> condition.matcher != HolidayMatcher.WORKDAY &&
            condition.matcher != HolidayMatcher.REST_DAY
        is RepeatCondition.WorkdayStreakMatch,
        is RepeatCondition.WorkdayPositionInPeriod,
        is RepeatCondition.WorkdayWithWeekday,
        -> true
        is RepeatCondition.CompareNumbers -> exprUsesHolidayData(condition.left) || exprUsesHolidayData(condition.right)
        else -> false
    }

    private fun exprUsesHolidayData(expr: NumberExpr): Boolean = when (expr) {
        is NumberExpr.Literal, is NumberExpr.VarNumberRead -> false
        is NumberExpr.DateMetric -> expr.metric in HOLIDAY_METRICS
        is NumberExpr.BinaryOp -> exprUsesHolidayData(expr.left) || exprUsesHolidayData(expr.right)
        is NumberExpr.Abs -> exprUsesHolidayData(expr.expr)
        is NumberExpr.IfElseNumber -> conditionUsesHolidayData(expr.condition) ||
            exprUsesHolidayData(expr.thenExpr) ||
            exprUsesHolidayData(expr.elseExpr)
    }

    private val HOLIDAY_METRICS = setOf(
        DateMetricKind.STREAK_INDEX_FROM_START,
        DateMetricKind.STREAK_INDEX_FROM_END,
        DateMetricKind.STREAK_LENGTH,
        DateMetricKind.WORKDAY_INDEX_IN_WEEK,
        DateMetricKind.WORKDAYS_IN_WEEK,
        DateMetricKind.WORKDAY_INDEX_IN_MONTH,
        DateMetricKind.WORKDAY_REVERSE_INDEX_IN_MONTH,
        DateMetricKind.DAYS_UNTIL_NEXT_WORKDAY,
        DateMetricKind.DAYS_UNTIL_NEXT_REST_DAY,
        DateMetricKind.DAYS_UNTIL_NEXT_STATUTORY_OFF,
        DateMetricKind.DAYS_UNTIL_NEXT_MAKEUP_WORK,
    )
}
