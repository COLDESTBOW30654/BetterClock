package de.jeanlucmakiola.clockula.data.alarms

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.ClockLimits
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.floret.prefs.toEnum
import kotlin.time.Instant

/** Entity ↔ domain. Reads are **forgiving**: a corrupt row degrades, never throws. */
object AlarmMapper {
    fun toDomain(entity: AlarmEntity): Alarm = Alarm(
        id = entity.id,
        time = TimeOfDay.clamped(entity.hour, entity.minute),
        label = entity.label,
        enabled = entity.enabled,
        repeatDays = RepeatDays.fromMask(entity.repeatDays),
        skipNextOccurrence = entity.skipNextOccurrence,
        ringtoneUri = entity.ringtoneUri?.takeIf { it.isNotBlank() },
        vibrate = entity.vibrate,
        snoozeMinutes = entity.snoozeMinutes?.coerceIn(ClockLimits.SNOOZE_MINUTES),
        snoozeLimit = entity.snoozeLimit?.coerceIn(ClockLimits.SNOOZE_LIMIT),
        volumeRampSeconds = entity.volumeRampSeconds?.coerceIn(ClockLimits.VOLUME_RAMP_SECONDS),
        // An absent challenge is an *override that isn't set*, so it stays null;
        // a stored name the app no longer knows degrades to NONE.
        dismissChallenge = entity.dismissChallenge?.toEnum(DismissChallenge.NONE),
        createdAt = Instant.fromEpochMilliseconds(entity.createdAt),
        updatedAt = Instant.fromEpochMilliseconds(entity.updatedAt),
        deleteAfterUse = entity.deleteAfterUse,
    )

    fun toDomain(entities: List<AlarmEntity>): List<Alarm> = entities.map(::toDomain)

    fun toEntity(alarm: Alarm): AlarmEntity = AlarmEntity(
        id = alarm.id,
        hour = alarm.time.hour,
        minute = alarm.time.minute,
        label = alarm.label,
        enabled = alarm.enabled,
        repeatDays = alarm.repeatDays.mask,
        skipNextOccurrence = alarm.skipNextOccurrence,
        ringtoneUri = alarm.ringtoneUri,
        vibrate = alarm.vibrate,
        snoozeMinutes = alarm.snoozeMinutes,
        snoozeLimit = alarm.snoozeLimit,
        volumeRampSeconds = alarm.volumeRampSeconds,
        dismissChallenge = alarm.dismissChallenge?.name,
        createdAt = alarm.createdAt.toEpochMilliseconds(),
        updatedAt = alarm.updatedAt.toEpochMilliseconds(),
        deleteAfterUse = alarm.deleteAfterUse,
    )

    /** id = 0, createdAt = updatedAt = [now]. */
    fun toEntity(draft: AlarmDraft, now: Instant): AlarmEntity = AlarmEntity(
        id = 0L,
        hour = draft.time.hour,
        minute = draft.time.minute,
        label = draft.label,
        enabled = draft.enabled,
        repeatDays = draft.repeatDays.mask,
        skipNextOccurrence = false,
        ringtoneUri = draft.ringtoneUri,
        vibrate = draft.vibrate,
        snoozeMinutes = draft.snoozeMinutes,
        snoozeLimit = draft.snoozeLimit,
        volumeRampSeconds = draft.volumeRampSeconds,
        dismissChallenge = draft.dismissChallenge?.name,
        createdAt = now.toEpochMilliseconds(),
        updatedAt = now.toEpochMilliseconds(),
        deleteAfterUse = draft.deleteAfterUse,
    )
}
