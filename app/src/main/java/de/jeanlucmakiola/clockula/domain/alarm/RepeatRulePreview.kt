package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.holiday.DayStatus
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant

data class PreviewOccurrence(
    val date: LocalDate,
    val instant: Instant,
    val dayStatus: DayStatus,
    val isSkipped: Boolean,
)

/**
 * 供 UI / ViewModel 调用的未来响铃预览入口，避免上层直接引用 `AlarmOccurrences`（满足 ArchitectureRulesTest）。
 */
object RepeatRulePreview {
    fun upcoming(
        time: TimeOfDay,
        rule: RepeatRule,
        after: Instant,
        zone: ZoneId,
        holidays: HolidayDayResolver,
        notBefore: LocalDate? = null,
        pause: PauseRange? = null,
        skipFirst: Boolean = false,
        count: Int = 3,
    ): List<PreviewOccurrence> {
        if (count <= 0) return emptyList()
        val limit = if (!rule.isRepeating) 1 else count
        return AlarmOccurrences.sequence(
            time = time,
            repeatDays = RepeatDays.NONE,
            after = after,
            zone = zone,
            notBefore = notBefore,
            pause = pause,
            repeatRule = rule,
            holidays = holidays,
        )
            .take(limit)
            .mapIndexed { index, instant ->
                val date = java.time.Instant.ofEpochMilli(instant.toEpochMilliseconds())
                    .atZone(zone)
                    .toLocalDate()
                PreviewOccurrence(
                    date = date,
                    instant = instant,
                    dayStatus = holidays.resolve(date),
                    isSkipped = skipFirst && rule.isRepeating && index == 0,
                )
            }
            .toList()
    }
}

