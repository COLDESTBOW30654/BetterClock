package de.jeanlucmakiola.clockula.data.alarms

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import kotlinx.coroutines.flow.Flow

interface AlarmRepository {
    fun alarms(): Flow<List<Alarm>>
    fun alarm(id: Long): Flow<Alarm?>
    suspend fun find(id: Long): Alarm?
    suspend fun enabledAlarms(): List<Alarm>
    suspend fun create(draft: AlarmDraft): Long
    suspend fun update(alarm: Alarm)
    suspend fun delete(id: Long)
    suspend fun setEnabled(id: Long, enabled: Boolean)
    suspend fun setSkipNextOccurrence(id: Long, skip: Boolean)
}
