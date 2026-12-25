package de.jeanlucmakiola.clockula.domain.repeat

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.time.Instant

/**
 * 闹钟重复规则的统一纯 JVM 模型。
 * 保留 [RepeatDays] 仅服务于星期模式、就寝模式与系统 AlarmClock 协议互操作。
 */
sealed interface RepeatRule {
    val isRepeating: Boolean

    data object Once : RepeatRule {
        override val isRepeating: Boolean = false
    }

    data class Weekly(val days: RepeatDays) : RepeatRule {
        override val isRepeating: Boolean get() = days.isRepeating
    }

    /** 智能工作日：周一至周五（排除法定节假日）+ 周末调休补班 + 手动覆盖优先。 */
    data object SmartWorkday : RepeatRule {
        override val isRepeating: Boolean = true
    }

    /** 智能休息日：周末（排除调休补班）+ 法定节假日 + 手动覆盖优先。 */
    data object SmartRestDay : RepeatRule {
        override val isRepeating: Boolean = true
    }

    /** Scratch 3.0 积木条件树。 */
    data class Custom(
        val root: RepeatCondition,
        val variables: List<AlarmVariableDecl> = emptyList(),
    ) : RepeatRule {
        override val isRepeating: Boolean = true
    }

    companion object {
        fun fromLegacy(days: RepeatDays): RepeatRule =
            if (!days.isRepeating) Once else Weekly(days)

        /** 转为旧 7 位星期掩码；非 Weekly 模式返回 NONE，防止旧调用方误判星期。 */
        fun legacyMask(rule: RepeatRule): RepeatDays = when (rule) {
            is Weekly -> rule.days
            Once, SmartWorkday, SmartRestDay, is Custom -> RepeatDays.NONE
        }
    }
}

sealed interface RepeatCondition {
    /** 逻辑「且」：全部子条件成立。 */
    data class AllOf(val children: List<RepeatCondition>) : RepeatCondition

    /** 逻辑「或」：任一子条件成立。 */
    data class AnyOf(val children: List<RepeatCondition>) : RepeatCondition

    /** 逻辑「异或」：恰好 1 个子条件成立。 */
    data class Xor(val children: List<RepeatCondition>) : RepeatCondition

    /** 至少 N 个子条件成立。 */
    data class AtLeastN(val n: Int, val children: List<RepeatCondition>) : RepeatCondition

    /** 逻辑「非」：子条件不成立（排除条件）。 */
    data class Not(val child: RepeatCondition) : RepeatCondition

    /** 条件分支（布尔表达式）：若 condition 为真取 thenBranch，否则取 elseBranch。 */
    data class IfThenElse(
        val condition: RepeatCondition,
        val thenBranch: RepeatCondition,
        val elseBranch: RepeatCondition,
    ) : RepeatCondition

    /** 相对日期偏移包装（-30..+30 天）：例如 offsetDays = 1 + 休息日 表示「明天是休息日」。 */
    data class DateOffset(val offsetDays: Int, val condition: RepeatCondition) : RepeatCondition

    /** 星期勾选（1..7 位掩码）。 */
    data class DaysOfWeek(val days: RepeatDays) : RepeatCondition

    /** 工作日 / 休息日 / 智能工作日 / 智能休息日 / 法定假日 / 调休补班。 */
    data class HolidayState(val matcher: HolidayMatcher) : RepeatCondition

    /** 连续工作日 / 休息日区间位置筛选（第一天、最后一天、第 N 天、倒数第 N 天）。 */
    data class WorkdayStreakMatch(
        val target: DayKindFilter,
        val position: StreakPosition,
        val nth: Int = 1,
    ) : RepeatCondition

    /** 自然周 / 自然月内的第 N 个 / 倒数第 N 个 / 最后一个工作日。 */
    data class WorkdayPositionInPeriod(
        val period: WorkdayPeriod,
        val index: Int,
        val fromEnd: Boolean = false,
    ) : RepeatCondition

    /** 工作日/休息日 与 星期几 组合匹配（当天命中 / 当前连续区间包含指定星期）。 */
    data class WorkdayWithWeekday(
        val target: DayKindFilter,
        val days: RepeatDays,
        val matchMode: WeekdayMatchMode = WeekdayMatchMode.ON_DAY,
    ) : RepeatCondition

    /** ISO 周单双周（大小周）。 */
    data class WeekParity(val parity: WeekParityMode) : RepeatCondition

    /** 季度（1..4）。 */
    data class QuarterOfYear(val quarters: Set<Int>) : RepeatCondition

    /** 是否闰年。 */
    data object LeapYear : RepeatCondition

    /** 年中第几天区间（1..366）。 */
    data class DayOfYearRange(val startDay: Int, val endDay: Int) : RepeatCondition

    /** 每月倒数第 N 天（1 = 月末，2 = 倒数第二天...）。 */
    data class MonthDaysFromEnd(val offsets: Set<Int>) : RepeatCondition

    /** 按年重复公历日期（生日/纪念日）。 */
    data class YearlyDate(val month: Int, val day: Int) : RepeatCondition

    /** 每隔 N 天（自锚定日期起算）。 */
    data class EveryNDays(val anchor: LocalDate, val interval: Int) : RepeatCondition

    /** 每隔 N 周的指定星期（自锚定日期所在 ISO 周一起算）。 */
    data class EveryNWeeks(val anchor: LocalDate, val interval: Int, val days: RepeatDays) : RepeatCondition

    /** 每隔 N 个月的第几日（超过当月天数时自动跳过该月）。 */
    data class EveryNMonths(val anchor: LocalDate, val interval: Int, val dayOfMonth: Int) : RepeatCondition

    /** 每月第几天（1..31）及可选月末。 */
    data class DaysOfMonth(val days: Set<Int>, val includeLastDay: Boolean) : RepeatCondition

    /** 每月第 N 个星期 X（ordinal: 1..5 或 -1 表示最后一个）。 */
    data class NthWeekdayOfMonth(val ordinal: Int, val dayOfWeek: DayOfWeek) : RepeatCondition

    /** 指定若干公历日期。 */
    data class ExactDates(val dates: Set<LocalDate>) : RepeatCondition

    /** 指定公历日期区间（含起止）。 */
    data class DateRange(val start: LocalDate, val end: LocalDate) : RepeatCondition

    /** 指定月份（1..12）。 */
    data class MonthsOfYear(val months: Set<Int>) : RepeatCondition

    /** 农历日期匹配（months 为空表示不限农历月份，如每月初一/十五；支持月末与闰月模式）。 */
    data class LunarDateMatch(
        val months: Set<Int>,
        val days: Set<Int>,
        val includeLastDay: Boolean,
        val leapMode: LeapMonthMode,
    ) : RepeatCondition

    /** 传统农历特殊节日（除夕、春节、元宵等）。 */
    data class LunarSpecialDay(val kind: LunarSpecialKind) : RepeatCondition

    /** 二十四节气匹配。 */
    data class SolarTermMatch(val terms: Set<SolarTerm>) : RepeatCondition

    /** 指定节气前后 N 天（-15..+15）。 */
    data class SolarTermOffset(val term: SolarTerm, val offsetDays: Int) : RepeatCondition

    /** 可嵌套数值比较菱形积木 `< left op right >`。 */
    data class CompareNumbers(
        val left: NumberExpr,
        val op: CompareOp,
        val right: NumberExpr,
    ) : RepeatCondition

    /** 读取用户自定义布尔变量。 */
    data class VarBoolRead(val name: String) : RepeatCondition

    /** 全局规则选择器：闹钟时间早于 / 晚于 / 处于区间。 */
    data class AlarmTimeCompare(
        val op: TimeCompareOp,
        val start: TimeOfDay,
        val end: TimeOfDay? = null,
    ) : RepeatCondition

    /** 全局规则选择器：闹钟标签匹配。 */
    data class AlarmLabelMatch(
        val mode: LabelMatchMode,
        val query: String,
        val ignoreCase: Boolean = true,
    ) : RepeatCondition

    /** 全局规则选择器：仅重复闹钟 / 仅单次闹钟。 */
    data class AlarmKindMatch(val repeatingOnly: Boolean) : RepeatCondition

    /** 全局规则选择器：指定闹钟 ID 集合。 */
    data class AlarmIdMatch(val alarmIds: Set<Long>) : RepeatCondition
}

/** 可嵌套 Scratch 圆角胶囊数值表达式积木 `(...)`。 */
sealed interface NumberExpr {
    data class Literal(val value: Int) : NumberExpr

    data class DateMetric(val metric: DateMetricKind) : NumberExpr

    data class BinaryOp(
        val op: MathOp,
        val left: NumberExpr,
        val right: NumberExpr,
    ) : NumberExpr

    data class Abs(val expr: NumberExpr) : NumberExpr

    data class VarNumberRead(val name: String) : NumberExpr

    data class IfElseNumber(
        val condition: RepeatCondition,
        val thenExpr: NumberExpr,
        val elseExpr: NumberExpr,
    ) : NumberExpr
}

enum class HolidayMatcher {
    WORKDAY,
    REST_DAY,
    SMART_WORKDAY,
    SMART_REST_DAY,
    STATUTORY_OFF_DAY,
    MAKEUP_WORKDAY,
}

enum class DayKindFilter {
    SMART_WORKDAY,
    SMART_REST_DAY,
}

enum class StreakPosition {
    FIRST_DAY,
    LAST_DAY,
    NTH_FROM_START,
    NTH_FROM_END,
}

enum class WorkdayPeriod {
    WEEK,
    MONTH,
}

enum class WeekdayMatchMode {
    ON_DAY,
    RUN_CONTAINS,
}

enum class WeekParityMode {
    ODD_WEEK,
    EVEN_WEEK,
}

enum class LeapMonthMode {
    REGULAR_ONLY,
    LEAP_ONLY,
    BOTH,
}

enum class LunarSpecialKind {
    NEW_YEARS_EVE,
    SPRING_FESTIVAL,
    LANTERN_FESTIVAL,
    DRAGON_BOAT,
    QIXI,
    MID_AUTUMN,
    DOUBLE_NINTH,
    LABA,
}

enum class CompareOp {
    EQ,
    NEQ,
    LT,
    LTE,
    GT,
    GTE,
}

enum class MathOp {
    ADD,
    SUB,
    MUL,
    DIV,
    MOD,
    MIN,
    MAX,
}

enum class DateMetricKind {
    YEAR,
    MONTH,
    DAY_OF_MONTH,
    DAY_OF_WEEK,
    DAY_OF_YEAR,
    DAYS_IN_MONTH,
    ISO_WEEK_OF_YEAR,
    QUARTER,
    STREAK_INDEX_FROM_START,
    STREAK_INDEX_FROM_END,
    STREAK_LENGTH,
    WORKDAY_INDEX_IN_WEEK,
    WORKDAYS_IN_WEEK,
    WORKDAY_INDEX_IN_MONTH,
    WORKDAY_REVERSE_INDEX_IN_MONTH,
    DAYS_UNTIL_NEXT_WORKDAY,
    DAYS_UNTIL_NEXT_REST_DAY,
    DAYS_UNTIL_NEXT_STATUTORY_OFF,
    DAYS_UNTIL_NEXT_MAKEUP_WORK,
    LUNAR_MONTH,
    LUNAR_DAY,
    ALARM_HOUR,
    ALARM_MINUTE,
}

enum class TimeCompareOp {
    BEFORE,
    AFTER,
    AT_OR_BEFORE,
    AT_OR_AFTER,
    BETWEEN,
}

enum class LabelMatchMode {
    CONTAINS,
    STARTS_WITH,
    ENDS_WITH,
    EQUALS,
}

enum class VariableType {
    BOOLEAN,
    NUMBER,
}

data class AlarmVariableDecl(
    val name: String,
    val type: VariableType,
    val initialBool: Boolean = false,
    val initialNumber: Int = 0,
)

/** 规则模板（快照复制语义：应用到闹钟时复制 root，后续修改/删除模板不影响已设置闹钟）。 */
data class RepeatTemplate(
    val id: Long,
    val name: String,
    val root: RepeatCondition,
    val createdAt: Instant,
    val updatedAt: Instant,
)

object RepeatRuleLimits {
    const val MAX_DEPTH: Int = 8
    const val MAX_NODES: Int = 120
    const val MAX_INTERVAL: Int = 365
    const val MAX_VARIABLES: Int = 16
    const val MAX_DATE_OFFSET: Int = 30
    const val MAX_SOLAR_TERM_OFFSET: Int = 15
    const val MAX_SHIFT_MINUTES: Int = 180
    const val MAX_SEARCH_DAYS: Int = 1462
}
