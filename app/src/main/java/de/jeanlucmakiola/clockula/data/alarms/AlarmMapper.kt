package de.jeanlucmakiola.clockula.data.alarms

import de.jeanlucmakiola.clockula.data.repeat.RepeatRuleCodec
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmDates
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.ClockLimits
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.floret.prefs.toEnum
import java.time.LocalDate
import kotlin.time.Instant

/** Entity ↔ domain. Reads are **forgiving**: a corrupt row degrades, never throws. */
object AlarmMapper {
    fun toDomain(entity: AlarmEntity): Alarm {
        val repeatDays = RepeatDays.fromMask(entity.repeatDays)
        val repeatRule = RepeatRuleCodec.decodeRule(entity.repeatRuleJson)
            ?: RepeatRule.fromLegacy(repeatDays)
        val repeating = repeatRule.isRepeating
        return Alarm(
            id = entity.id,
            time = TimeOfDay.clamped(entity.hour, entity.minute),
            label = entity.label,
            enabled = entity.enabled,
            repeatDays = RepeatRule.legacyMask(repeatRule),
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
            // A date belongs to a one-shot alarm and a pause to a repeating one; the
            // other combination is never written, so reading it as absent is safe.
            scheduledDate = epochDay(entity.scheduledDate).takeUnless { repeating },
            pause = pauseOf(entity.pauseStart, entity.pauseEnd).takeIf { repeating },
            repeatRule = repeatRule,
            useGlobalRules = entity.useGlobalRules,
            disabledByGlobalRule = entity.disabledByGlobalRule?.takeIf(String::isNotBlank),
        )
    }

    fun toDomain(entities: List<AlarmEntity>): List<Alarm> = entities.map(::toDomain)

    fun toEntity(alarm: Alarm): AlarmEntity = AlarmEntity(
        id = alarm.id,
        hour = alarm.time.hour,
        minute = alarm.time.minute,
        label = alarm.label,
        enabled = alarm.enabled,
        repeatDays = RepeatRule.legacyMask(alarm.repeatRule).mask,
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
        scheduledDate = alarm.scheduledDate?.toEpochDay(),
        pauseStart = alarm.pause?.start?.toEpochDay(),
        pauseEnd = alarm.pause?.end?.toEpochDay(),
        repeatRuleJson = RepeatRuleCodec.encodeRule(alarm.repeatRule),
        useGlobalRules = alarm.useGlobalRules,
        disabledByGlobalRule = alarm.disabledByGlobalRule?.takeIf(String::isNotBlank),
    )

    /** id = 0, createdAt = updatedAt = [now]. */
    fun toEntity(draft: AlarmDraft, now: Instant): AlarmEntity = AlarmEntity(
        id = 0L,
        hour = draft.time.hour,
        minute = draft.time.minute,
        label = draft.label,
        enabled = draft.enabled,
        repeatDays = RepeatRule.legacyMask(draft.repeatRule).mask,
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
        repeatRuleJson = RepeatRuleCodec.encodeRule(draft.repeatRule),
        useGlobalRules = draft.useGlobalRules,
        disabledByGlobalRule = null,
    )

    /** Out of [AlarmDates]' range is corrupt, and reads as no date at all. */
    private fun epochDay(value: Long?): LocalDate? {
        if (value == null) return null
        if (value !in AlarmDates.MIN.toEpochDay()..AlarmDates.MAX.toEpochDay()) return null
        return LocalDate.ofEpochDay(value)
    }

    private fun pauseOf(start: Long?, end: Long?): PauseRange? {
        val from = epochDay(start) ?: return null
        val until = epochDay(end) ?: return null
        return PauseRange.ordered(from, until)
    }
}
