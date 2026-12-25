package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.alarms.AlarmDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmEntity
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateEntity
import de.jeanlucmakiola.clockula.data.backup.BackupDao
import de.jeanlucmakiola.clockula.data.holidays.HolidayEntryEntity
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateEntity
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
open class FakeAlarmDao(
    initial: List<AlarmEntity> = emptyList(),
    nextId: Long = 1L,
) : AlarmDao() {

    private val rows = MutableStateFlow(initial)
    private var nextRowId = maxOf(nextId, (initial.maxOfOrNull { it.id } ?: 0L) + 1L)

    /** The stored rows, for asserting that a call wrote nothing. */
    val stored: List<AlarmEntity> get() = sorted(rows.value)

    /**
     * `alarm_states.alarm_id` is declared `ON DELETE CASCADE`, so a deleted
     * alarm takes its ring state with it. The fake cannot infer that from a
     * schema it does not have, so the harness wires it here — otherwise a test
     * about a deleted alarm would leave an orphan row the real database cannot
     * hold.
     */
    var onDeleted: (suspend (Long) -> Unit)? = null

    override fun observeAll(): Flow<List<AlarmEntity>> = rows.map(::sorted)

    override fun observeById(id: Long): Flow<AlarmEntity?> =
        rows.map { rows -> rows.firstOrNull { it.id == id } }

    override suspend fun findById(id: Long): AlarmEntity? = rows.value.firstOrNull { it.id == id }

    override suspend fun enabled(): List<AlarmEntity> = sorted(rows.value).filter { it.enabled }

    override suspend fun insert(alarm: AlarmEntity): Long {
        val id = if (alarm.id == 0L) nextRowId else alarm.id
        // SQLite hands out `max(rowid) + 1`, so a row inserted with an explicit
        // id moves the allocator past it — the next generated id never collides.
        nextRowId = maxOf(nextRowId, id + 1L)
        rows.update { it + alarm.copy(id = id) }
        return id
    }

    override suspend fun insertIfAbsent(alarm: AlarmEntity): Long =
        if (rows.value.any { it.id == alarm.id }) -1L else insert(alarm)

    override suspend fun update(alarm: AlarmEntity) {
        rows.update { rows -> rows.map { if (it.id == alarm.id) alarm else it } }
    }

    override suspend fun deleteById(id: Long) {
        rows.update { rows -> rows.filterNot { it.id == id } }
        onDeleted?.invoke(id)
    }

    override suspend fun clearScheduledDate(id: Long, expected: Long, updatedAt: Long) {
        rows.update { rows ->
            rows.map {
                if (it.id == id && it.scheduledDate == expected) it.copy(scheduledDate = null, updatedAt = updatedAt) else it
            }
        }
    }

    override suspend fun clearPause(id: Long, expectedStart: Long, expectedEnd: Long, updatedAt: Long) {
        rows.update { rows ->
            rows.map {
                val start = it.pauseStart
                val end = it.pauseEnd
                val matches = start != null && end != null &&
                    minOf(start, end) == expectedStart && maxOf(start, end) == expectedEnd
                if (it.id == id && matches) {
                    it.copy(pauseStart = null, pauseEnd = null, updatedAt = updatedAt)
                } else {
                    it
                }
            }
        }
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long) {
        rows.update { rows ->
            rows.map {
                if (it.id == id) {
                    it.copy(
                        enabled = enabled,
                        disabledByGlobalRule = if (enabled) null else it.disabledByGlobalRule,
                        updatedAt = updatedAt,
                    )
                } else {
                    it
                }
            }
        }
    }

    override suspend fun disableByGlobalRule(id: Long, ruleName: String, updatedAt: Long) {
        rows.update { rows ->
            rows.map {
                if (it.id == id) {
                    it.copy(enabled = false, disabledByGlobalRule = ruleName, updatedAt = updatedAt)
                } else {
                    it
                }
            }
        }
    }

    override suspend fun setUseGlobalRules(id: Long, useGlobalRules: Boolean, updatedAt: Long) {
        rows.update { rows ->
            rows.map { if (it.id == id) it.copy(useGlobalRules = useGlobalRules, updatedAt = updatedAt) else it }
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

    override suspend fun running(): List<TimerEntity> = sorted(rows.value).filter { it.state == "RUNNING" }

    override suspend fun expired(): List<TimerEntity> = sorted(rows.value).filter { it.state == "EXPIRED" }

    override suspend fun maxSortOrder(): Int? = rows.value.maxOfOrNull { it.sortOrder }

    override suspend fun insert(timer: TimerEntity): Long {
        val id = if (timer.id == 0L) nextRowId++ else timer.id
        rows.update { it + timer.copy(id = id) }
        return id
    }

    override suspend fun insertIfAbsent(timer: TimerEntity): Long =
        if (rows.value.any { it.id == timer.id }) -1L else insert(timer)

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

    override suspend fun count(): Int = rows.value.size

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

/**
 * The `alarm_states` table in memory. When it is given the alarm table it
 * enforces the same foreign key SQLite would, so a test cannot write ring state
 * for an alarm that is no longer there and call it passing.
 */
class FakeAlarmStateDao(
    initial: List<AlarmStateEntity> = emptyList(),
    private val alarms: FakeAlarmDao? = null,
) : AlarmStateDao {

    private val rows = MutableStateFlow(initial)

    /** Every write this DAO has seen, so "a read wrote nothing" is assertable. */
    var writes: Int = 0
        private set

    val stored: List<AlarmStateEntity> get() = sorted(rows.value)

    override fun observeAll(): Flow<List<AlarmStateEntity>> = rows.map(::sorted)

    override suspend fun findByAlarmId(alarmId: Long): AlarmStateEntity? =
        rows.value.firstOrNull { it.alarmId == alarmId }

    override suspend fun ringing(): AlarmStateEntity? =
        rows.value.filter { it.ringingSince != null }.maxByOrNull { it.ringingSince!! }

    override suspend fun upsert(state: AlarmStateEntity) {
        alarms?.let { table ->
            check(table.stored.any { it.id == state.alarmId }) {
                "FOREIGN KEY constraint failed: no alarm ${state.alarmId}"
            }
        }
        writes++
        rows.update { rows -> rows.filterNot { it.alarmId == state.alarmId } + state }
    }

    override suspend fun deleteByAlarmId(alarmId: Long) {
        writes++
        rows.update { rows -> rows.filterNot { it.alarmId == alarmId } }
    }

    override suspend fun deleteAll() {
        writes++
        rows.value = emptyList()
    }

    private fun sorted(rows: List<AlarmStateEntity>): List<AlarmStateEntity> = rows.sortedBy { it.alarmId }
}

/**
 * Delegates to the real [FakeAlarmDao]/[FakeTimerDao]/[FakeWorldClockDao]
 * instances it is given, rather than holding its own storage — so a backup
 * test can read the same tables through [FakeAlarmDao.stored] etc. Deletes go
 * through each dao's own `deleteById`, so [FakeAlarmDao]'s `onDeleted` cascade
 * hook (wired to the state dao, exactly as [InteropHarness] wires it) still
 * fires for every alarm a replace removes.
 */
class FakeBackupDao(
    private val alarmDao: FakeAlarmDao,
    private val timerDao: FakeTimerDao,
    private val worldClockDao: FakeWorldClockDao,
) : BackupDao() {

    var failureBeforeReplace: RuntimeException? = null
    val storedTemplates: MutableList<RepeatTemplateEntity> = mutableListOf()
    val storedHolidays: MutableList<HolidayEntryEntity> = mutableListOf()

    override suspend fun replaceAll(
        alarms: List<AlarmEntity>,
        timers: List<TimerEntity>,
        worldClocks: List<WorldClockEntity>,
        repeatTemplates: List<RepeatTemplateEntity>,
        manualHolidayOverrides: List<HolidayEntryEntity>,
    ) {
        failureBeforeReplace?.let { throw it }
        super.replaceAll(alarms, timers, worldClocks, repeatTemplates, manualHolidayOverrides)
    }

    override suspend fun deleteAllAlarms() {
        for (row in alarmDao.stored) alarmDao.deleteById(row.id)
    }

    override suspend fun deleteAllTimers() {
        for (row in timerDao.stored) timerDao.deleteById(row.id)
    }

    override suspend fun deleteAllWorldClocks() {
        for (row in worldClockDao.stored) worldClockDao.deleteById(row.id)
    }

    override suspend fun deleteAllRepeatTemplates() {
        storedTemplates.clear()
    }

    override suspend fun deleteHolidaysBySource(source: String) {
        storedHolidays.removeAll { it.source == source }
    }

    override suspend fun insertAlarms(alarms: List<AlarmEntity>) {
        for (alarm in alarms) alarmDao.insert(alarm)
    }

    override suspend fun insertTimers(timers: List<TimerEntity>) {
        for (timer in timers) timerDao.insert(timer)
    }

    override suspend fun insertWorldClocks(worldClocks: List<WorldClockEntity>) {
        for (clock in worldClocks) worldClockDao.insert(clock)
    }

    override suspend fun insertRepeatTemplates(templates: List<RepeatTemplateEntity>) {
        storedTemplates.addAll(templates)
    }

    override suspend fun insertHolidayEntries(entries: List<HolidayEntryEntity>) {
        storedHolidays.addAll(entries)
    }
}
