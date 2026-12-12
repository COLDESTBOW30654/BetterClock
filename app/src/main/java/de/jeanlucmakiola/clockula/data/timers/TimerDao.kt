package de.jeanlucmakiola.clockula.data.timers

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TimerDao {
    @Query("SELECT * FROM timers ORDER BY sort_order, id")
    abstract fun observeAll(): Flow<List<TimerEntity>>

    @Query("SELECT * FROM timers WHERE id = :id LIMIT 1")
    abstract fun observeById(id: Long): Flow<TimerEntity?>

    @Query("SELECT * FROM timers WHERE id = :id LIMIT 1")
    abstract suspend fun findById(id: Long): TimerEntity?

    @Query("SELECT * FROM timers WHERE state = 'RUNNING'")
    abstract suspend fun running(): List<TimerEntity>

    @Query("SELECT * FROM timers WHERE state = 'EXPIRED'")
    abstract suspend fun expired(): List<TimerEntity>

    @Query("SELECT MAX(sort_order) FROM timers")
    abstract suspend fun maxSortOrder(): Int?

    @Insert
    abstract suspend fun insert(timer: TimerEntity): Long

    /** Inserts with the row's own id; -1 when that id is taken, which writes nothing. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertIfAbsent(timer: TimerEntity): Long

    @Update
    abstract suspend fun update(timer: TimerEntity)

    @Query("DELETE FROM timers WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("UPDATE timers SET sort_order = :sortOrder WHERE id = :id")
    abstract suspend fun setSortOrder(id: Long, sortOrder: Int)

    /**
     * Reads the row, applies [transform] and writes the result back **inside one
     * transaction**, so two writers — the ringing service marking a timer
     * expired and the user adding a minute to it — cannot both read the same row
     * and have one of the two writes disappear. A missing row, or a [transform]
     * that returns null, writes nothing.
     *
     * [transform] must be pure and must not touch the database: it runs while
     * the transaction is open.
     */
    @Transaction
    open suspend fun updateWithin(id: Long, transform: (TimerEntity) -> TimerEntity?) {
        val current = findById(id) ?: return
        val updated = transform(current) ?: return
        update(updated)
    }

    /** Rewrites sort_order to the position of each id. Unknown ids match no row and are ignored. */
    @Transaction
    open suspend fun reorder(idsInOrder: List<Long>) {
        idsInOrder.forEachIndexed { index, id -> setSortOrder(id, index) }
    }
}
