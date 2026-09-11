package de.jeanlucmakiola.clockula.data.alarms

import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The ring-state table as the engine sees it. A missing row is a fact rather
 * than an error — an alarm that has never rung reads back as the initial record
 * and nothing is written until there is something to write.
 */
@Singleton
class AlarmStateRepositoryImpl @Inject constructor(
    private val dao: AlarmStateDao,
) : AlarmStateRepository {

    override fun states(): Flow<List<AlarmRingState>> = dao.observeAll().map(AlarmStateMapper::toDomain)

    override suspend fun state(alarmId: Long): AlarmRingState =
        dao.findByAlarmId(alarmId)?.let(AlarmStateMapper::toDomain) ?: AlarmRingState.initial(alarmId)

    override suspend fun save(state: AlarmRingState) = dao.upsert(AlarmStateMapper.toEntity(state))

    override suspend fun ringing(): AlarmRingState? = dao.ringing()?.let(AlarmStateMapper::toDomain)

    override suspend fun clear(alarmId: Long) = dao.deleteByAlarmId(alarmId)

    override suspend fun clearAll() = dao.deleteAll()
}
