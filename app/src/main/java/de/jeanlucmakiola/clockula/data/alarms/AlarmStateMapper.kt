package de.jeanlucmakiola.clockula.data.alarms

import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import kotlin.time.Instant

/**
 * Entity ↔ domain. Reads are **forgiving**: a corrupt row degrades, never
 * throws. An absent column and a stored epoch-zero are different facts and stay
 * different — null means "never happened".
 */
object AlarmStateMapper {
    fun toDomain(entity: AlarmStateEntity): AlarmRingState = AlarmRingState(
        alarmId = entity.alarmId,
        snoozedUntil = entity.snoozedUntil?.toInstant(),
        snoozeCount = entity.snoozeCount.coerceAtLeast(0),
        ringingSince = entity.ringingSince?.toInstant(),
        handledOccurrence = entity.handledOccurrence?.toInstant(),
        skippedOccurrence = entity.skippedOccurrence?.toInstant(),
    )

    fun toDomain(entities: List<AlarmStateEntity>): List<AlarmRingState> = entities.map(::toDomain)

    fun toEntity(state: AlarmRingState): AlarmStateEntity = AlarmStateEntity(
        alarmId = state.alarmId,
        snoozedUntil = state.snoozedUntil?.toEpochMilliseconds(),
        snoozeCount = state.snoozeCount,
        ringingSince = state.ringingSince?.toEpochMilliseconds(),
        handledOccurrence = state.handledOccurrence?.toEpochMilliseconds(),
        skippedOccurrence = state.skippedOccurrence?.toEpochMilliseconds(),
    )

    private fun Long.toInstant(): Instant = Instant.fromEpochMilliseconds(this)
}
