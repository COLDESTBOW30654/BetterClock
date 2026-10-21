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

    /**
     * Puts a deleted alarm back under its own id, timestamps and all — the
     * Undo after a delete. `alarms.id` is `AUTOINCREMENT`, so no new alarm can
     * have claimed it; should the id be taken all the same, nothing is written
     * and the answer is false, rather than a crash or an overwrite.
     */
    suspend fun restore(alarm: Alarm): Boolean
    suspend fun setEnabled(id: Long, enabled: Boolean)
    suspend fun setSkipNextOccurrence(id: Long, skip: Boolean)

    /**
     * Transactional read-modify-write. Stamps `updated_at` from the wall clock
     * and keeps the id, so a concurrent `setEnabled` from the engine cannot be
     * clobbered by a stale whole-row write. A missing id writes nothing.
     */
    suspend fun edit(id: Long, transform: (Alarm) -> Alarm)
}
