package de.jeanlucmakiola.clockula.data.repeat

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.CompareOp
import de.jeanlucmakiola.clockula.domain.repeat.DateMetricKind
import de.jeanlucmakiola.clockula.domain.repeat.DayKindFilter
import de.jeanlucmakiola.clockula.domain.repeat.HolidayMatcher
import de.jeanlucmakiola.clockula.domain.repeat.LabelMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.LeapMonthMode
import de.jeanlucmakiola.clockula.domain.repeat.LunarSpecialKind
import de.jeanlucmakiola.clockula.domain.repeat.MathOp
import de.jeanlucmakiola.clockula.domain.repeat.NumberExpr
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import de.jeanlucmakiola.clockula.domain.repeat.StreakPosition
import de.jeanlucmakiola.clockula.domain.repeat.TimeCompareOp
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import de.jeanlucmakiola.clockula.domain.repeat.WeekParityMode
import de.jeanlucmakiola.clockula.domain.repeat.WeekdayMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.WorkdayPeriod
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * `RepeatRule` / `RepeatCondition` / `NumberExpr` <-> JSON 编解码器（版本化信封 `v = 2`，完全兼容读取 `v = 1`）。
 * 读取容错：遇到损坏 JSON、未知节点或越界值时返回 null 或安全钳制，绝不崩溃。
 */
object RepeatRuleCodec {
    internal val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encodeRule(rule: RepeatRule): String? = when (rule) {
        RepeatRule.Once, is RepeatRule.Weekly -> null
        else -> json.encodeToString(
            RepeatRuleEnvelopeDto.serializer(),
            RepeatRuleEnvelopeDto(v = 2, rule = rule.toDto()),
        )
    }

    fun decodeRule(raw: String?): RepeatRule? {
        if (raw.isNullOrBlank()) return null
        return try {
            val env = json.decodeFromString(RepeatRuleEnvelopeDto.serializer(), raw)
            env.rule.toDomain()
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun encodeCondition(condition: RepeatCondition): String =
        json.encodeToString(ConditionDto.serializer(), condition.toDto())

    fun decodeCondition(raw: String?): RepeatCondition? {
        if (raw.isNullOrBlank()) return null
        return try {
            json.decodeFromString(ConditionDto.serializer(), raw).toDomain()
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeParseException) {
            null
        }
    }

    @Serializable
    internal data class RepeatRuleEnvelopeDto(
        val v: Int = 2,
        val rule: RepeatRuleDto,
    )

    @Serializable
    internal data class VariableDeclDto(
        val name: String,
        val type: String,
        val initialBool: Boolean = false,
        val initialNumber: Int = 0,
    )

    @Serializable
    internal sealed interface RepeatRuleDto {
        @Serializable
        @SerialName("once")
        data object Once : RepeatRuleDto

        @Serializable
        @SerialName("weekly")
        data class Weekly(val mask: Int) : RepeatRuleDto

        @Serializable
        @SerialName("smart_workday")
        data object SmartWorkday : RepeatRuleDto

        @Serializable
        @SerialName("smart_rest_day")
        data object SmartRestDay : RepeatRuleDto

        @Serializable
        @SerialName("custom")
        data class Custom(
            val root: ConditionDto,
            val variables: List<VariableDeclDto> = emptyList(),
        ) : RepeatRuleDto
    }

    @Serializable
    internal sealed interface ConditionDto {
        @Serializable
        @SerialName("all_of")
        data class AllOf(val children: List<ConditionDto> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("any_of")
        data class AnyOf(val children: List<ConditionDto> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("xor")
        data class Xor(val children: List<ConditionDto> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("at_least_n")
        data class AtLeastN(val n: Int = 1, val children: List<ConditionDto> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("not")
        data class Not(val child: ConditionDto) : ConditionDto

        @Serializable
        @SerialName("if_then_else")
        data class IfThenElse(
            val condition: ConditionDto,
            val thenBranch: ConditionDto,
            val elseBranch: ConditionDto,
        ) : ConditionDto

        @Serializable
        @SerialName("date_offset")
        data class DateOffset(val offsetDays: Int, val condition: ConditionDto) : ConditionDto

        @Serializable
        @SerialName("days_of_week")
        data class DaysOfWeek(val mask: Int) : ConditionDto

        @Serializable
        @SerialName("holiday_state")
        data class HolidayState(val matcher: String) : ConditionDto

        @Serializable
        @SerialName("workday_streak")
        data class WorkdayStreakMatch(
            val target: String,
            val position: String,
            val nth: Int = 1,
        ) : ConditionDto

        @Serializable
        @SerialName("workday_in_period")
        data class WorkdayPositionInPeriod(
            val period: String,
            val index: Int = 1,
            val fromEnd: Boolean = false,
        ) : ConditionDto

        @Serializable
        @SerialName("workday_with_weekday")
        data class WorkdayWithWeekday(
            val target: String,
            val mask: Int,
            val matchMode: String = WeekdayMatchMode.ON_DAY.name,
        ) : ConditionDto

        @Serializable
        @SerialName("week_parity")
        data class WeekParity(val parity: String) : ConditionDto

        @Serializable
        @SerialName("quarter_of_year")
        data class QuarterOfYear(val quarters: List<Int> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("leap_year")
        data object LeapYear : ConditionDto

        @Serializable
        @SerialName("day_of_year_range")
        data class DayOfYearRange(val startDay: Int, val endDay: Int) : ConditionDto

        @Serializable
        @SerialName("month_days_from_end")
        data class MonthDaysFromEnd(val offsets: List<Int> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("yearly_date")
        data class YearlyDate(val month: Int, val day: Int) : ConditionDto

        @Serializable
        @SerialName("every_n_days")
        data class EveryNDays(val anchor: String, val interval: Int) : ConditionDto

        @Serializable
        @SerialName("every_n_weeks")
        data class EveryNWeeks(val anchor: String, val interval: Int, val mask: Int) : ConditionDto

        @Serializable
        @SerialName("every_n_months")
        data class EveryNMonths(val anchor: String, val interval: Int, val dayOfMonth: Int) : ConditionDto

        @Serializable
        @SerialName("days_of_month")
        data class DaysOfMonth(val days: List<Int> = emptyList(), val includeLastDay: Boolean = false) : ConditionDto

        @Serializable
        @SerialName("nth_weekday_of_month")
        data class NthWeekdayOfMonth(val ordinal: Int, val dayOfWeek: String) : ConditionDto

        @Serializable
        @SerialName("exact_dates")
        data class ExactDates(val dates: List<String> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("date_range")
        data class DateRange(val start: String, val end: String) : ConditionDto

        @Serializable
        @SerialName("months_of_year")
        data class MonthsOfYear(val months: List<Int> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("lunar_date")
        data class LunarDateMatch(
            val months: List<Int> = emptyList(),
            val days: List<Int> = emptyList(),
            val includeLastDay: Boolean = false,
            val leapMode: String = LeapMonthMode.REGULAR_ONLY.name,
        ) : ConditionDto

        @Serializable
        @SerialName("lunar_special")
        data class LunarSpecialDay(val kind: String) : ConditionDto

        @Serializable
        @SerialName("solar_term")
        data class SolarTermMatch(val terms: List<String> = emptyList()) : ConditionDto

        @Serializable
        @SerialName("solar_term_offset")
        data class SolarTermOffset(val term: String, val offsetDays: Int = 0) : ConditionDto

        @Serializable
        @SerialName("compare_numbers")
        data class CompareNumbers(
            val left: NumberExprDto,
            val op: String,
            val right: NumberExprDto,
        ) : ConditionDto

        @Serializable
        @SerialName("var_bool")
        data class VarBoolRead(val name: String) : ConditionDto

        @Serializable
        @SerialName("alarm_time_compare")
        data class AlarmTimeCompare(
            val op: String,
            val startMinutes: Int,
            val endMinutes: Int? = null,
        ) : ConditionDto

        @Serializable
        @SerialName("alarm_label_match")
        data class AlarmLabelMatch(
            val mode: String,
            val query: String,
            val ignoreCase: Boolean = true,
        ) : ConditionDto

        @Serializable
        @SerialName("alarm_kind_match")
        data class AlarmKindMatch(val repeatingOnly: Boolean) : ConditionDto

        @Serializable
        @SerialName("alarm_id_match")
        data class AlarmIdMatch(val alarmIds: List<Long> = emptyList()) : ConditionDto
    }

    @Serializable
    internal sealed interface NumberExprDto {
        @Serializable
        @SerialName("literal")
        data class Literal(val value: Int) : NumberExprDto

        @Serializable
        @SerialName("metric")
        data class DateMetric(val metric: String) : NumberExprDto

        @Serializable
        @SerialName("binary")
        data class BinaryOp(val op: String, val left: NumberExprDto, val right: NumberExprDto) : NumberExprDto

        @Serializable
        @SerialName("abs")
        data class Abs(val expr: NumberExprDto) : NumberExprDto

        @Serializable
        @SerialName("var_num")
        data class VarNumberRead(val name: String) : NumberExprDto

        @Serializable
        @SerialName("if_else_num")
        data class IfElseNumber(
            val condition: ConditionDto,
            val thenExpr: NumberExprDto,
            val elseExpr: NumberExprDto,
        ) : NumberExprDto
    }

    internal fun AlarmVariableDecl.toDto(): VariableDeclDto = VariableDeclDto(
        name = name,
        type = type.name,
        initialBool = initialBool,
        initialNumber = initialNumber,
    )

    internal fun VariableDeclDto.toDomain(): AlarmVariableDecl? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val t = VariableType.entries.firstOrNull { it.name == type } ?: return null
        return AlarmVariableDecl(
            name = trimmed,
            type = t,
            initialBool = initialBool,
            initialNumber = initialNumber,
        )
    }

    private fun RepeatRule.toDto(): RepeatRuleDto = when (this) {
        RepeatRule.Once -> RepeatRuleDto.Once
        is RepeatRule.Weekly -> RepeatRuleDto.Weekly(days.mask)
        RepeatRule.SmartWorkday -> RepeatRuleDto.SmartWorkday
        RepeatRule.SmartRestDay -> RepeatRuleDto.SmartRestDay
        is RepeatRule.Custom -> RepeatRuleDto.Custom(
            root = root.toDto(),
            variables = variables.map { it.toDto() },
        )
    }

    private fun RepeatRuleDto.toDomain(): RepeatRule? = when (this) {
        RepeatRuleDto.Once -> RepeatRule.Once
        is RepeatRuleDto.Weekly -> RepeatRule.fromLegacy(RepeatDays.fromMask(mask))
        RepeatRuleDto.SmartWorkday -> RepeatRule.SmartWorkday
        RepeatRuleDto.SmartRestDay -> RepeatRule.SmartRestDay
        is RepeatRuleDto.Custom -> root.toDomain()?.let { rootCond ->
            RepeatRule.Custom(
                root = rootCond,
                variables = variables.mapNotNull { it.toDomain() },
            )
        }
    }

    internal fun RepeatCondition.toDto(): ConditionDto = when (this) {
        is RepeatCondition.AllOf -> ConditionDto.AllOf(children.map { it.toDto() })
        is RepeatCondition.AnyOf -> ConditionDto.AnyOf(children.map { it.toDto() })
        is RepeatCondition.Xor -> ConditionDto.Xor(children.map { it.toDto() })
        is RepeatCondition.AtLeastN -> ConditionDto.AtLeastN(n, children.map { it.toDto() })
        is RepeatCondition.Not -> ConditionDto.Not(child.toDto())
        is RepeatCondition.IfThenElse -> ConditionDto.IfThenElse(
            condition = condition.toDto(),
            thenBranch = thenBranch.toDto(),
            elseBranch = elseBranch.toDto(),
        )
        is RepeatCondition.DateOffset -> ConditionDto.DateOffset(offsetDays, condition.toDto())
        is RepeatCondition.DaysOfWeek -> ConditionDto.DaysOfWeek(days.mask)
        is RepeatCondition.HolidayState -> ConditionDto.HolidayState(matcher.name)
        is RepeatCondition.WorkdayStreakMatch -> ConditionDto.WorkdayStreakMatch(
            target = target.name,
            position = position.name,
            nth = nth,
        )
        is RepeatCondition.WorkdayPositionInPeriod -> ConditionDto.WorkdayPositionInPeriod(
            period = period.name,
            index = index,
            fromEnd = fromEnd,
        )
        is RepeatCondition.WorkdayWithWeekday -> ConditionDto.WorkdayWithWeekday(
            target = target.name,
            mask = days.mask,
            matchMode = matchMode.name,
        )
        is RepeatCondition.WeekParity -> ConditionDto.WeekParity(parity.name)
        is RepeatCondition.QuarterOfYear -> ConditionDto.QuarterOfYear(quarters.sorted())
        RepeatCondition.LeapYear -> ConditionDto.LeapYear
        is RepeatCondition.DayOfYearRange -> ConditionDto.DayOfYearRange(startDay, endDay)
        is RepeatCondition.MonthDaysFromEnd -> ConditionDto.MonthDaysFromEnd(offsets.sorted())
        is RepeatCondition.YearlyDate -> ConditionDto.YearlyDate(month, day)
        is RepeatCondition.EveryNDays -> ConditionDto.EveryNDays(anchor.toString(), interval)
        is RepeatCondition.EveryNWeeks -> ConditionDto.EveryNWeeks(anchor.toString(), interval, days.mask)
        is RepeatCondition.EveryNMonths -> ConditionDto.EveryNMonths(anchor.toString(), interval, dayOfMonth)
        is RepeatCondition.DaysOfMonth -> ConditionDto.DaysOfMonth(days.sorted(), includeLastDay)
        is RepeatCondition.NthWeekdayOfMonth -> ConditionDto.NthWeekdayOfMonth(ordinal, dayOfWeek.name)
        is RepeatCondition.ExactDates -> ConditionDto.ExactDates(dates.sorted().map { it.toString() })
        is RepeatCondition.DateRange -> ConditionDto.DateRange(start.toString(), end.toString())
        is RepeatCondition.MonthsOfYear -> ConditionDto.MonthsOfYear(months.sorted())
        is RepeatCondition.LunarDateMatch -> ConditionDto.LunarDateMatch(
            months = months.sorted(),
            days = days.sorted(),
            includeLastDay = includeLastDay,
            leapMode = leapMode.name,
        )
        is RepeatCondition.LunarSpecialDay -> ConditionDto.LunarSpecialDay(kind.name)
        is RepeatCondition.SolarTermMatch -> ConditionDto.SolarTermMatch(terms.map { it.name }.sorted())
        is RepeatCondition.SolarTermOffset -> ConditionDto.SolarTermOffset(term.name, offsetDays)
        is RepeatCondition.CompareNumbers -> ConditionDto.CompareNumbers(left.toDto(), op.name, right.toDto())
        is RepeatCondition.VarBoolRead -> ConditionDto.VarBoolRead(name)
        is RepeatCondition.AlarmTimeCompare -> ConditionDto.AlarmTimeCompare(
            op = op.name,
            startMinutes = start.minutesOfDay,
            endMinutes = end?.minutesOfDay,
        )
        is RepeatCondition.AlarmLabelMatch -> ConditionDto.AlarmLabelMatch(mode.name, query, ignoreCase)
        is RepeatCondition.AlarmKindMatch -> ConditionDto.AlarmKindMatch(repeatingOnly)
        is RepeatCondition.AlarmIdMatch -> ConditionDto.AlarmIdMatch(alarmIds.sorted())
    }

    internal fun ConditionDto.toDomain(): RepeatCondition? = when (this) {
        is ConditionDto.AllOf -> RepeatCondition.AllOf(children.mapNotNull { it.toDomain() })
        is ConditionDto.AnyOf -> RepeatCondition.AnyOf(children.mapNotNull { it.toDomain() })
        is ConditionDto.Xor -> RepeatCondition.Xor(children.mapNotNull { it.toDomain() })
        is ConditionDto.AtLeastN -> RepeatCondition.AtLeastN(
            n = n.coerceAtLeast(1),
            children = children.mapNotNull { it.toDomain() },
        )
        is ConditionDto.Not -> child.toDomain()?.let(RepeatCondition::Not)
        is ConditionDto.IfThenElse -> {
            val c = condition.toDomain() ?: return null
            val t = thenBranch.toDomain() ?: return null
            val e = elseBranch.toDomain() ?: return null
            RepeatCondition.IfThenElse(c, t, e)
        }
        is ConditionDto.DateOffset -> condition.toDomain()?.let {
            RepeatCondition.DateOffset(
                offsetDays = offsetDays.coerceIn(-RepeatRuleLimits.MAX_DATE_OFFSET, RepeatRuleLimits.MAX_DATE_OFFSET),
                condition = it,
            )
        }
        is ConditionDto.DaysOfWeek -> RepeatCondition.DaysOfWeek(RepeatDays.fromMask(mask))
        is ConditionDto.HolidayState -> HolidayMatcher.entries.firstOrNull { it.name == matcher }
            ?.let(RepeatCondition::HolidayState)
        is ConditionDto.WorkdayStreakMatch -> {
            val t = DayKindFilter.entries.firstOrNull { it.name == target } ?: return null
            val p = StreakPosition.entries.firstOrNull { it.name == position } ?: return null
            RepeatCondition.WorkdayStreakMatch(t, p, nth.coerceIn(1, 60))
        }
        is ConditionDto.WorkdayPositionInPeriod -> {
            val p = WorkdayPeriod.entries.firstOrNull { it.name == period } ?: return null
            RepeatCondition.WorkdayPositionInPeriod(p, index.coerceIn(1, 31), fromEnd)
        }
        is ConditionDto.WorkdayWithWeekday -> {
            val t = DayKindFilter.entries.firstOrNull { it.name == target } ?: return null
            val m = WeekdayMatchMode.entries.firstOrNull { it.name == matchMode } ?: WeekdayMatchMode.ON_DAY
            RepeatCondition.WorkdayWithWeekday(t, RepeatDays.fromMask(mask), m)
        }
        is ConditionDto.WeekParity -> WeekParityMode.entries.firstOrNull { it.name == parity }
            ?.let(RepeatCondition::WeekParity)
        is ConditionDto.QuarterOfYear -> RepeatCondition.QuarterOfYear(quarters.filter { it in 1..4 }.toSet())
        ConditionDto.LeapYear -> RepeatCondition.LeapYear
        is ConditionDto.DayOfYearRange -> RepeatCondition.DayOfYearRange(
            startDay = startDay.coerceIn(1, 366),
            endDay = endDay.coerceIn(1, 366),
        )
        is ConditionDto.MonthDaysFromEnd -> RepeatCondition.MonthDaysFromEnd(offsets.filter { it in 1..31 }.toSet())
        is ConditionDto.YearlyDate -> RepeatCondition.YearlyDate(month.coerceIn(1, 12), day.coerceIn(1, 31))
        is ConditionDto.EveryNDays -> RepeatCondition.EveryNDays(
            anchor = LocalDate.parse(anchor),
            interval = interval.coerceIn(1, RepeatRuleLimits.MAX_INTERVAL),
        )
        is ConditionDto.EveryNWeeks -> RepeatCondition.EveryNWeeks(
            anchor = LocalDate.parse(anchor),
            interval = interval.coerceIn(1, RepeatRuleLimits.MAX_INTERVAL),
            days = RepeatDays.fromMask(mask),
        )
        is ConditionDto.EveryNMonths -> RepeatCondition.EveryNMonths(
            anchor = LocalDate.parse(anchor),
            interval = interval.coerceIn(1, RepeatRuleLimits.MAX_INTERVAL),
            dayOfMonth = dayOfMonth.coerceIn(1, 31),
        )
        is ConditionDto.DaysOfMonth -> RepeatCondition.DaysOfMonth(
            days = days.filter { it in 1..31 }.toSet(),
            includeLastDay = includeLastDay,
        )
        is ConditionDto.NthWeekdayOfMonth -> DayOfWeek.entries.firstOrNull { it.name == dayOfWeek }?.let { dow ->
            val ord = if (ordinal == -1 || ordinal in 1..5) ordinal else 1
            RepeatCondition.NthWeekdayOfMonth(ord, dow)
        }
        is ConditionDto.ExactDates -> RepeatCondition.ExactDates(
            dates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet(),
        )
        is ConditionDto.DateRange -> {
            val a = LocalDate.parse(start)
            val b = LocalDate.parse(end)
            if (b.isBefore(a)) RepeatCondition.DateRange(b, a) else RepeatCondition.DateRange(a, b)
        }
        is ConditionDto.MonthsOfYear -> RepeatCondition.MonthsOfYear(months.filter { it in 1..12 }.toSet())
        is ConditionDto.LunarDateMatch -> RepeatCondition.LunarDateMatch(
            months = months.filter { it in 1..12 }.toSet(),
            days = days.filter { it in 1..30 }.toSet(),
            includeLastDay = includeLastDay,
            leapMode = LeapMonthMode.entries.firstOrNull { it.name == leapMode } ?: LeapMonthMode.REGULAR_ONLY,
        )
        is ConditionDto.LunarSpecialDay -> LunarSpecialKind.entries.firstOrNull { it.name == kind }
            ?.let(RepeatCondition::LunarSpecialDay)
        is ConditionDto.SolarTermMatch -> RepeatCondition.SolarTermMatch(
            terms.mapNotNull { name -> SolarTerm.entries.firstOrNull { it.name == name } }.toSet(),
        )
        is ConditionDto.SolarTermOffset -> SolarTerm.entries.firstOrNull { it.name == term }?.let { t ->
            RepeatCondition.SolarTermOffset(
                term = t,
                offsetDays = offsetDays.coerceIn(
                    -RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET,
                    RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET,
                ),
            )
        }
        is ConditionDto.CompareNumbers -> {
            val l = left.toDomain() ?: return null
            val r = right.toDomain() ?: return null
            val o = CompareOp.entries.firstOrNull { it.name == op } ?: return null
            RepeatCondition.CompareNumbers(l, o, r)
        }
        is ConditionDto.VarBoolRead -> RepeatCondition.VarBoolRead(name.trim())
        is ConditionDto.AlarmTimeCompare -> {
            val o = TimeCompareOp.entries.firstOrNull { it.name == op } ?: return null
            val s = minutesToTime(startMinutes)
            val e = endMinutes?.let(::minutesToTime)
            RepeatCondition.AlarmTimeCompare(o, s, e)
        }
        is ConditionDto.AlarmLabelMatch -> {
            val m = LabelMatchMode.entries.firstOrNull { it.name == mode } ?: LabelMatchMode.CONTAINS
            RepeatCondition.AlarmLabelMatch(m, query, ignoreCase)
        }
        is ConditionDto.AlarmKindMatch -> RepeatCondition.AlarmKindMatch(repeatingOnly)
        is ConditionDto.AlarmIdMatch -> RepeatCondition.AlarmIdMatch(alarmIds.toSet())
    }

    internal fun NumberExpr.toDto(): NumberExprDto = when (this) {
        is NumberExpr.Literal -> NumberExprDto.Literal(value)
        is NumberExpr.DateMetric -> NumberExprDto.DateMetric(metric.name)
        is NumberExpr.BinaryOp -> NumberExprDto.BinaryOp(op.name, left.toDto(), right.toDto())
        is NumberExpr.Abs -> NumberExprDto.Abs(expr.toDto())
        is NumberExpr.VarNumberRead -> NumberExprDto.VarNumberRead(name)
        is NumberExpr.IfElseNumber -> NumberExprDto.IfElseNumber(
            condition = condition.toDto(),
            thenExpr = thenExpr.toDto(),
            elseExpr = elseExpr.toDto(),
        )
    }

    internal fun NumberExprDto.toDomain(): NumberExpr? = when (this) {
        is NumberExprDto.Literal -> NumberExpr.Literal(value)
        is NumberExprDto.DateMetric -> DateMetricKind.entries.firstOrNull { it.name == metric }
            ?.let(NumberExpr::DateMetric)
        is NumberExprDto.BinaryOp -> {
            val o = MathOp.entries.firstOrNull { it.name == op } ?: return null
            val l = left.toDomain() ?: return null
            val r = right.toDomain() ?: return null
            NumberExpr.BinaryOp(o, l, r)
        }
        is NumberExprDto.Abs -> expr.toDomain()?.let(NumberExpr::Abs)
        is NumberExprDto.VarNumberRead -> NumberExpr.VarNumberRead(name.trim())
        is NumberExprDto.IfElseNumber -> {
            val c = condition.toDomain() ?: return null
            val t = thenExpr.toDomain() ?: return null
            val e = elseExpr.toDomain() ?: return null
            NumberExpr.IfElseNumber(c, t, e)
        }
    }

    private fun minutesToTime(minutes: Int): TimeOfDay {
        val clamped = minutes.coerceIn(0, 24 * 60 - 1)
        return TimeOfDay(clamped / 60, clamped % 60)
    }
}
