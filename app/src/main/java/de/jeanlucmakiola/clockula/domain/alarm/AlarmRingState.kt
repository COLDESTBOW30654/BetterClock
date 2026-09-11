package de.jeanlucmakiola.clockula.domain.alarm

import kotlin.time.Instant

/** Volatile per-alarm ring state. Persisted in `alarm_states` (schema v2). */
data class AlarmRingState(
    val alarmId: Long,
    val snoozedUntil: Instant? = null,
    val snoozeCount: Int = 0,
    val ringingSince: Instant? = null,
    val handledOccurrence: Instant? = null,
    val skippedOccurrence: Instant? = null,
) {
    val isRinging: Boolean get() = ringingSince != null

    val isSnoozed: Boolean get() = snoozedUntil != null

    companion object {
        /** The record an alarm with no stored row reads back as. */
        fun initial(alarmId: Long): AlarmRingState = AlarmRingState(alarmId = alarmId)
    }
}
