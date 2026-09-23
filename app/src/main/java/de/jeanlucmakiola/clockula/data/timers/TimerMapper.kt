package de.jeanlucmakiola.clockula.data.timers

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.floret.prefs.toEnum
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

object TimerMapper {
    fun toDomain(entity: TimerEntity): Timer = Timer(
        id = entity.id,
        label = entity.label,
        duration = entity.durationMillis.coerceAtLeast(0L).milliseconds,
        state = entity.state.toEnum(TimerState.IDLE),
        remaining = entity.remainingMillis.coerceAtLeast(0L).milliseconds,
        startedAtElapsedRealtime = entity.startedAtElapsedRealtimeMillis?.milliseconds,
        endsAtElapsedRealtime = entity.endsAtElapsedRealtimeMillis?.milliseconds,
        endsAtWallClock = entity.endsAtWallClockMillis?.let(Instant::fromEpochMilliseconds),
        ringtoneUri = entity.ringtoneUri?.takeIf { it.isNotBlank() },
        sortOrder = entity.sortOrder,
        createdAt = Instant.fromEpochMilliseconds(entity.createdAt),
        updatedAt = Instant.fromEpochMilliseconds(entity.updatedAt),
        deleteAfterUse = entity.deleteAfterUse,
    )

    fun toDomain(entities: List<TimerEntity>): List<Timer> = entities.map(::toDomain)

    fun toEntity(timer: Timer): TimerEntity = TimerEntity(
        id = timer.id,
        label = timer.label,
        durationMillis = timer.duration.inWholeMilliseconds,
        state = timer.state.name,
        remainingMillis = timer.remaining.inWholeMilliseconds,
        startedAtElapsedRealtimeMillis = timer.startedAtElapsedRealtime?.inWholeMilliseconds,
        endsAtElapsedRealtimeMillis = timer.endsAtElapsedRealtime?.inWholeMilliseconds,
        endsAtWallClockMillis = timer.endsAtWallClock?.toEpochMilliseconds(),
        ringtoneUri = timer.ringtoneUri,
        sortOrder = timer.sortOrder,
        createdAt = timer.createdAt.toEpochMilliseconds(),
        updatedAt = timer.updatedAt.toEpochMilliseconds(),
        deleteAfterUse = timer.deleteAfterUse,
    )

    fun toEntity(draft: TimerDraft, sortOrder: Int, now: Instant): TimerEntity {
        val duration = draft.duration.coerceAtLeast(Duration.ZERO)
        return TimerEntity(
            id = 0L,
            label = draft.label,
            durationMillis = duration.inWholeMilliseconds,
            state = TimerState.IDLE.name,
            remainingMillis = duration.inWholeMilliseconds,
            startedAtElapsedRealtimeMillis = null,
            endsAtElapsedRealtimeMillis = null,
            endsAtWallClockMillis = null,
            ringtoneUri = draft.ringtoneUri,
            sortOrder = sortOrder,
            createdAt = now.toEpochMilliseconds(),
            updatedAt = now.toEpochMilliseconds(),
            deleteAfterUse = draft.deleteAfterUse,
        )
    }
}
