package de.jeanlucmakiola.clockula.data.alarms

import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import kotlinx.coroutines.flow.Flow

interface AlarmStateRepository {
    fun states(): Flow<List<AlarmRingState>>

    /** Never null: an alarm with no row reads back as [AlarmRingState.initial]. Writes nothing. */
    suspend fun state(alarmId: Long): AlarmRingState

    suspend fun save(state: AlarmRingState)

    /** The single ringing alarm, if any. Most-recent `ringingSince` wins if two rows disagree. */
    suspend fun ringing(): AlarmRingState?

    suspend fun clear(alarmId: Long)

    suspend fun clearAll()
}
