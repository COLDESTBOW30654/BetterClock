package de.jeanlucmakiola.clockula.data.alarms

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmStateDao {
    @Query("SELECT * FROM alarm_states")
    fun observeAll(): Flow<List<AlarmStateEntity>>

    @Query("SELECT * FROM alarm_states WHERE alarm_id = :alarmId LIMIT 1")
    suspend fun findByAlarmId(alarmId: Long): AlarmStateEntity?

    @Query("SELECT * FROM alarm_states WHERE ringing_since IS NOT NULL ORDER BY ringing_since DESC LIMIT 1")
    suspend fun ringing(): AlarmStateEntity?

    @Upsert
    suspend fun upsert(state: AlarmStateEntity)

    @Query("DELETE FROM alarm_states WHERE alarm_id = :alarmId")
    suspend fun deleteByAlarmId(alarmId: Long)

    @Query("DELETE FROM alarm_states")
    suspend fun deleteAll()
}
