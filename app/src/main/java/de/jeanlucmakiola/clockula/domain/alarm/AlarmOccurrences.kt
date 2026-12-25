package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.holiday.DayStreakAnalyzer
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.repeat.AlarmEvaluationContext
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEffect
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEvaluator
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleEvaluator
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** 经全局规则求值与时间偏移后的单个候选触发实例。 */
data class ResolvedOccurrence(
    val baseDate: LocalDate,
    val instant: Instant,
    val effect: GlobalAlarmEffect,
)

/**
 * Local-date iteration into absolute instants. The one place in the app that
 * knows a DST gap or overlap exists: a next fire time is re-resolved from the
 * local time-of-day and the zone, never derived by adding millis to the last one
 * (docs/PLAN.md §4).
 */
object AlarmOccurrences {

    fun at(date: LocalDate, time: TimeOfDay, zone: ZoneId): Instant =
        ZonedDateTime.of(date, LocalTime.of(time.hour, time.minute), zone)
            .toInstant()
            .let { Instant.fromEpochMilliseconds(it.toEpochMilli()) }

    fun sequence(
        time: TimeOfDay,
        repeatDays: RepeatDays,
        after: Instant,
        zone: ZoneId,
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
        repeatRule: RepeatRule = RepeatRule.fromLegacy(repeatDays),
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
    ): Sequence<Instant> = sequenceWithEffects(
        time = time,
        repeatDays = repeatDays,
        after = after,
        zone = zone,
        notBefore = notBefore,
        pause = pause,
        repeatRule = repeatRule,
        holidays = holidays,
        alarm = null,
        globalProgram = null,
    ).map { it.instant }

    /**
     * 带全局规则求值与跨午夜偏移（`-180..+180` 分钟）的严格单调递增候选序列。
     * 按原定触发日 [baseDate] 评估条件，仅平移该次实际响铃时刻。
     */
    fun sequenceWithEffects(
        time: TimeOfDay,
        repeatDays: RepeatDays,
        after: Instant,
        zone: ZoneId,
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
        repeatRule: RepeatRule = RepeatRule.fromLegacy(repeatDays),
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
        alarm: Alarm? = null,
        globalProgram: GlobalAlarmProgram? = null,
    ): Sequence<ResolvedOccurrence> = Sequence {
        iterator {
            val analyzer = DayStreakAnalyzer(holidays)
            var date = firstDateFor(after, zone).let { first ->
                if (notBefore != null && notBefore.isAfter(first)) notBefore else first
            }
            var previous: Instant? = null
            val hasGlobal = globalProgram?.enabled == true && (alarm == null || alarm.useGlobalRules)
            // 智能模式与积木规则最多向前检索 MAX_SEARCH_DAYS（4 年），防止矛盾条件死循环。
            val bounded = repeatRule !is RepeatRule.Once && repeatRule !is RepeatRule.Weekly || hasGlobal
            var scannedDays = 0
            while (!bounded || scannedDays < RepeatRuleLimits.MAX_SEARCH_DAYS) {
                if (pause != null && date in pause) {
                    val skipped = java.time.temporal.ChronoUnit.DAYS.between(date, pause.end.plusDays(1)).toInt()
                    date = pause.end.plusDays(1)
                    if (bounded) scannedDays += skipped.coerceAtLeast(1)
                    continue
                }
                val ctx = AlarmEvaluationContext(
                    date = date,
                    alarm = alarm,
                    holidays = holidays,
                    streakAnalyzer = analyzer,
                )
                if (RepeatRuleEvaluator.matches(repeatRule, ctx)) {
                    val effect = if (hasGlobal) {
                        GlobalAlarmEvaluator.evaluate(globalProgram, ctx, captureTrace = false)
                    } else {
                        GlobalAlarmEffect.NONE
                    }
                    if (!effect.skipToday) {
                        val baseInstant = at(date, time, zone)
                        val candidate = if (effect.shiftMinutes != 0) {
                            baseInstant + effect.shiftMinutes.minutes
                        } else {
                            baseInstant
                        }
                        val last = previous
                        if (candidate > after && (last == null || candidate > last)) {
                            previous = candidate
                            yield(ResolvedOccurrence(baseDate = date, instant = candidate, effect = effect))
                        }
                    }
                }
                date = date.plusDays(1)
                if (bounded) scannedDays += 1
            }
        }
    }

    fun next(
        time: TimeOfDay,
        repeatDays: RepeatDays,
        after: Instant,
        zone: ZoneId,
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
        repeatRule: RepeatRule = RepeatRule.fromLegacy(repeatDays),
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
    ): Instant? = sequence(time, repeatDays, after, zone, notBefore, pause, repeatRule, holidays).firstOrNull()

    fun firstDateFor(after: Instant, zone: ZoneId): LocalDate = after.localDate(zone).minusDays(1)

    private fun Instant.localDate(zone: ZoneId): LocalDate =
        java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone).toLocalDate()
}
