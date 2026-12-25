package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEffect
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant

enum class FireSource { NONE, OCCURRENCE, SNOOZE, RESUMED_RING }

/**
 * What one alarm resolves to, plus the state as it should now be persisted and
 * the two instructions that live outside the state table.
 */
data class AlarmResolution(
    val alarmId: Long,
    val nextFire: Instant?,
    val source: FireSource,
    val state: AlarmRingState,
    val clearSkipFlag: Boolean = false,
    val disableAlarm: Boolean = false,
    /** The scheduled date can no longer change a candidate: drop it from the row. */
    val clearScheduledDate: Boolean = false,
    /** The pause has ended: drop it from the row. */
    val clearPause: Boolean = false,
    /** 全局规则对该次触发产生的合成效果（不会在列表预览时执行停用写库）。 */
    val globalEffect: GlobalAlarmEffect = GlobalAlarmEffect.NONE,
    /** 原定触发本地日期（跨午夜偏移时仍按该日期追溯规则）。 */
    val baseDate: LocalDate? = null,
)

/**
 * Pure. Never touches a repository, a clock or `ZoneId.systemDefault()`.
 */
object AlarmResolver {
    fun resolve(
        alarm: Alarm,
        state: AlarmRingState,
        now: Instant,
        zone: ZoneId,
        autoSilenceAfter: Duration,
        fireGrace: Duration = AlarmRing.FIRE_GRACE,
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
        globalProgram: GlobalAlarmProgram? = null,
    ): AlarmResolution {
        val firstDate = AlarmOccurrences.firstDateFor(now - fireGrace, zone)
        val scheduledDate = alarm.scheduledDate
        val pause = alarm.pause
        return resolveRing(alarm, state, now, zone, autoSilenceAfter, fireGrace, holidays, globalProgram).copy(
            clearScheduledDate = scheduledDate != null && !scheduledDate.isAfter(firstDate),
            clearPause = pause != null && pause.end.isBefore(firstDate),
        )
    }

    private fun resolveRing(
        alarm: Alarm,
        state: AlarmRingState,
        now: Instant,
        zone: ZoneId,
        autoSilenceAfter: Duration,
        fireGrace: Duration,
        holidays: HolidayDayResolver,
        globalProgram: GlobalAlarmProgram?,
    ): AlarmResolution {
        if (!alarm.enabled) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.NONE,
                state = AlarmRingState(alarmId = state.alarmId, handledOccurrence = state.handledOccurrence),
            )
        }

        val ringingSince = state.ringingSince
        if (ringingSince != null && now - ringingSince < autoSilenceAfter) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.RESUMED_RING,
                state = state,
            )
        }
        var working = if (ringingSince == null) {
            state
        } else {
            state.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0)
        }

        val snoozedUntil = working.snoozedUntil
        val snoozeGrace = AlarmRing.snoozeGrace(autoSilenceAfter)
        val snoozePending = snoozedUntil != null && now - snoozedUntil < snoozeGrace
        if (snoozedUntil != null && !snoozePending) {
            working = working.copy(snoozedUntil = null, snoozeCount = 0)
        }

        if (snoozedUntil != null && snoozePending) {
            val snoozing = working
            val armed = snoozing.skippedOccurrence
            val occurrence = candidates(alarm, snoozing, now, zone, fireGrace, holidays, globalProgram)
                .firstOrNull { armed == null || it.instant > armed }
            return if (occurrence != null && occurrence.instant < snoozedUntil) {
                AlarmResolution(
                    alarmId = alarm.id,
                    nextFire = occurrence.instant,
                    source = FireSource.OCCURRENCE,
                    state = working,
                    globalEffect = occurrence.effect,
                    baseDate = occurrence.baseDate,
                )
            } else {
                AlarmResolution(alarm.id, snoozedUntil, FireSource.SNOOZE, working)
            }
        }

        val closedAsMissed = ringingSince != null || snoozedUntil != null
        if (closedAsMissed && !alarm.isRepeating) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.NONE,
                state = working.copy(skippedOccurrence = null),
                clearSkipFlag = alarm.skipNextOccurrence,
                disableAlarm = true,
            )
        }

        if (!alarm.skipNextOccurrence) {
            val next = candidates(alarm, working, now, zone, fireGrace, holidays, globalProgram).firstOrNull()
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = next?.instant,
                source = if (next == null) FireSource.NONE else FireSource.OCCURRENCE,
                state = working.copy(skippedOccurrence = null),
                globalEffect = next?.effect ?: GlobalAlarmEffect.NONE,
                baseDate = next?.baseDate,
            )
        }

        if (!alarm.isRepeating) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.NONE,
                state = working.copy(skippedOccurrence = null),
                clearSkipFlag = true,
                disableAlarm = true,
            )
        }

        val watermark = working.skippedOccurrence
            ?: candidates(alarm, working, now, zone, fireGrace, holidays, globalProgram).firstOrNull()?.instant
            ?: return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.NONE,
                state = working.copy(skippedOccurrence = null),
                clearSkipFlag = true,
            )
        val consumed = watermark <= now
        val afterSkip = candidates(alarm, working, now, zone, fireGrace, holidays, globalProgram)
            .firstOrNull { it.instant > watermark }
        return AlarmResolution(
            alarmId = alarm.id,
            nextFire = afterSkip?.instant,
            source = if (afterSkip == null) FireSource.NONE else FireSource.OCCURRENCE,
            state = if (consumed) {
                working.copy(
                    skippedOccurrence = null,
                    handledOccurrence = maxOf(watermark, working.handledOccurrence ?: watermark),
                )
            } else {
                working.copy(skippedOccurrence = watermark)
            },
            clearSkipFlag = consumed,
            globalEffect = afterSkip?.effect ?: GlobalAlarmEffect.NONE,
            baseDate = afterSkip?.baseDate,
        )
    }

    private fun candidates(
        alarm: Alarm,
        state: AlarmRingState,
        now: Instant,
        zone: ZoneId,
        fireGrace: Duration,
        holidays: HolidayDayResolver,
        globalProgram: GlobalAlarmProgram?,
    ): Sequence<ResolvedOccurrence> {
        val handled = state.handledOccurrence
        return AlarmOccurrences.sequenceWithEffects(
            time = alarm.time,
            repeatDays = alarm.repeatDays,
            after = now - fireGrace,
            zone = zone,
            notBefore = alarm.scheduledDate,
            pause = alarm.pause,
            repeatRule = alarm.repeatRule,
            holidays = holidays,
            alarm = alarm,
            globalProgram = globalProgram,
        ).filterNot { handled != null && it.instant <= handled && it.instant <= now }
    }
}
