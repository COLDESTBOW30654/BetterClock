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
     * Undo after a delete. False when that id is taken (a backup restore
     * landed in between), in which case nothing is written. `alarms.id` is
     * `AUTOINCREMENT`, so a new alarm can never have claimed it.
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
