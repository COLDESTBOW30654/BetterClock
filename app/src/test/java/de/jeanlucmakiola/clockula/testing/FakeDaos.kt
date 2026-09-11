package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.alarms.AlarmDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmEntity
import de.jeanlucmakiola.clockula.data.stopwatch.LapDao
import de.jeanlucmakiola.clockula.data.stopwatch.LapEntity
import de.jeanlucmakiola.clockula.data.timers.TimerDao
import de.jeanlucmakiola.clockula.data.timers.TimerEntity
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockDao
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory stand-ins for the four DAOs, each backed by a [MutableStateFlow] so
 * a write re-emits on the observing flow exactly as Room's would. The three
 * abstract DAOs are *extended*, not reimplemented, so their `@Transaction`
 * default bodies are the ones under test.
 */
class FakeAlarmDao(
    initial: List<AlarmEntity> = emptyList(),
    nextId: Long = 1L,
) : AlarmDao {

    private val rows = MutableStateFlow(initial)
    private var nextRowId = maxOf(nextId, (initial.maxOfOrNull { it.id } ?: 0L) + 1L)

    /** The stored rows, for asserting that a call wrote nothing. */
    val stored: List<AlarmEntity> get() = sorted(rows.value)

    override fun observeAll(): Flow<List<AlarmEntity>> = rows.map(::sorted)

    override fun observeById(id: Long): Flow<AlarmEntity?> =
        rows.map { rows -> rows.firstOrNull { it.id == id } }

    override suspend fun findById(id: Long): AlarmEntity? = rows.value.firstOrNull { it.id == id }

    override suspend fun enabled(): List<AlarmEntity> = sorted(rows.value).filter { it.enabled }

    override suspend fun insert(alarm: AlarmEntity): Long {
        val id = if (alarm.id == 0L) nextRowId++ else alarm.id
        rows.update { it + alarm.copy(id = id) }
        return id
    }

    override suspend fun update(alarm: AlarmEntity) {
        rows.update { rows -> rows.map { if (it.id == alarm.id) alarm else it } }
    }

    override suspend fun deleteById(id: Long) {
        rows.update { rows -> rows.filterNot { it.id == id } }
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long) {
        rows.update { rows ->
            rows.map { if (it.id == id) it.copy(enabled = enabled, updatedAt = updatedAt) else it }
        }
    }

    override suspend fun setSkipNextOccurrence(id: Long, skip: Boolean, updatedAt: Long) {
        rows.update { rows ->
            rows.map { if (it.id == id) it.copy(skipNextOccurrence = skip, updatedAt = updatedAt) else it }
        }
    }

    private fun sorted(rows: List<AlarmEntity>): List<AlarmEntity> =
        rows.sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
}

open class FakeTimerDao(initial: List<TimerEntity> = emptyList()) : TimerDao() {

    private val rows = MutableStateFlow(initial)
    private var nextRowId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    val stored: List<TimerEntity> get() = sorted(rows.value)

    override fun observeAll(): Flow<List<TimerEntity>> = rows.map(::sorted)

    override fun observeById(id: Long): Flow<TimerEntity?> =
        rows.map { rows -> rows.firstOrNull { it.id == id } }

    override suspend fun findById(id: Long): TimerEntity? = rows.value.firstOrNull { it.id == id }

    override suspend fun maxSortOrder(): Int? = rows.value.maxOfOrNull { it.sortOrder }

    override suspend fun insert(timer: TimerEntity): Long {
        val id = if (timer.id == 0L) nextRowId++ else timer.id
        rows.update { it + timer.copy(id = id) }
        return id
    }

    override suspend fun update(timer: TimerEntity) {
        rows.update { rows -> rows.map { if (it.id == timer.id) timer else it } }
    }

    override suspend fun deleteById(id: Long) {
        rows.update { rows -> rows.filterNot { it.id == id } }
    }

    override suspend fun setSortOrder(id: Long, sortOrder: Int) {
        rows.update { rows -> rows.map { if (it.id == id) it.copy(sortOrder = sortOrder) else it } }
    }

    private fun sorted(rows: List<TimerEntity>): List<TimerEntity> =
        rows.sortedWith(compareBy({ it.sortOrder }, { it.id }))
}

open class FakeWorldClockDao(initial: List<WorldClockEntity> = emptyList()) : WorldClockDao() {

    private val rows = MutableStateFlow(initial)
    private var nextRowId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    val stored: List<WorldClockEntity> get() = sorted(rows.value)

    override fun observeAll(): Flow<List<WorldClockEntity>> = rows.map(::sorted)

    override suspend fun findByZoneId(zoneId: String): WorldClockEntity? =
        rows.value.firstOrNull { it.zoneId == zoneId }

    override suspend fun maxSortOrder(): Int? = rows.value.maxOfOrNull { it.sortOrder }

    /** Mirrors `OnConflictStrategy.IGNORE` on the unique `zone_id` index. */
    override suspend fun insert(clock: WorldClockEntity): Long {
        if (rows.value.any { it.zoneId == clock.zoneId }) return -1L
        val id = if (clock.id == 0L) nextRowId++ else clock.id
        rows.update { it + clock.copy(id = id) }
        return id
    }

    override suspend fun setLabel(id: Long, label: String?) {
        rows.update { rows -> rows.map { if (it.id == id) it.copy(label = label) else it } }
    }

    override suspend fun setSortOrder(id: Long, sortOrder: Int) {
        rows.update { rows -> rows.map { if (it.id == id) it.copy(sortOrder = sortOrder) else it } }
    }

    override suspend fun deleteById(id: Long) {
        rows.update { rows -> rows.filterNot { it.id == id } }
    }

    private fun sorted(rows: List<WorldClockEntity>): List<WorldClockEntity> =
        rows.sortedWith(compareBy({ it.sortOrder }, { it.id }))
}

class FakeLapDao(initial: List<LapEntity> = emptyList()) : LapDao() {

    private val rows = MutableStateFlow(initial)
    private var nextRowId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    val stored: List<LapEntity> get() = rows.value.sortedBy { it.lapIndex }

    override fun observeAll(): Flow<List<LapEntity>> = rows.map { rows -> rows.sortedBy { it.lapIndex } }

    override suspend fun latest(): LapEntity? = rows.value.maxByOrNull { it.lapIndex }

    /** The unique `lap_index` index, enforced the way SQLite would. */
    override suspend fun insert(lap: LapEntity): Long {
        check(rows.value.none { it.lapIndex == lap.lapIndex }) { "duplicate lap_index: ${lap.lapIndex}" }
        val id = if (lap.id == 0L) nextRowId++ else lap.id
        rows.update { it + lap.copy(id = id) }
        return id
    }

    override suspend fun deleteAll() {
        rows.value = emptyList()
    }
}
