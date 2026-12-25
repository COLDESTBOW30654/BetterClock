package de.jeanlucmakiola.clockula.data.alarms

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * An alarm *record* follows the wall clock: its timestamps are calendar facts,
 * unlike a running timer's anchors. Room dispatches its own queries, so nothing
 * here wraps a call in `withContext`.
 */
@Singleton
class AlarmRepositoryImpl @Inject constructor(
    private val dao: AlarmDao,
    private val wallClock: WallClock,
) : AlarmRepository {

    override fun alarms(): Flow<List<Alarm>> = dao.observeAll().map(AlarmMapper::toDomain)

    override fun alarm(id: Long): Flow<Alarm?> = dao.observeById(id).map { it?.let(AlarmMapper::toDomain) }

    override suspend fun find(id: Long): Alarm? = dao.findById(id)?.let(AlarmMapper::toDomain)

    override suspend fun enabledAlarms(): List<Alarm> = AlarmMapper.toDomain(dao.enabled())

    override suspend fun create(draft: AlarmDraft): Long =
        dao.insert(AlarmMapper.toEntity(draft, wallClock.now()))

    override suspend fun update(alarm: Alarm) {
        dao.update(AlarmMapper.toEntity(alarm).copy(updatedAt = wallClock.now().toEpochMilliseconds()))
    }

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun restore(alarm: Alarm): Boolean =
        dao.insertIfAbsent(AlarmMapper.toEntity(alarm)) != -1L

    override suspend fun setEnabled(id: Long, enabled: Boolean) =
        dao.setEnabled(id, enabled, wallClock.now().toEpochMilliseconds())

    override suspend fun disableByGlobalRule(id: Long, ruleName: String) =
        dao.disableByGlobalRule(id, ruleName, wallClock.now().toEpochMilliseconds())

    override suspend fun setUseGlobalRules(id: Long, useGlobalRules: Boolean) =
        dao.setUseGlobalRules(id, useGlobalRules, wallClock.now().toEpochMilliseconds())

    override suspend fun setSkipNextOccurrence(id: Long, skip: Boolean) =
        dao.setSkipNextOccurrence(id, skip, wallClock.now().toEpochMilliseconds())

    override suspend fun clearScheduledDate(id: Long, expected: LocalDate) =
        dao.clearScheduledDate(id, expected.toEpochDay(), wallClock.now().toEpochMilliseconds())

    override suspend fun clearPause(id: Long, expected: PauseRange) =
        dao.clearPause(id, expected.start.toEpochDay(), expected.end.toEpochDay(), wallClock.now().toEpochMilliseconds())

    override suspend fun edit(id: Long, transform: (Alarm) -> Alarm) {
        val updatedAt = wallClock.now().toEpochMilliseconds()
        dao.updateWithin(id) { entity ->
            // The id is forced back on, so a transform can change a field but
            // never move the row; the read and the write are one transaction, so
            // a concurrent `setEnabled` from the engine is not clobbered.
            AlarmMapper.toEntity(transform(AlarmMapper.toDomain(entity)))
                .copy(id = entity.id, createdAt = entity.createdAt, updatedAt = updatedAt)
        }
    }
}
