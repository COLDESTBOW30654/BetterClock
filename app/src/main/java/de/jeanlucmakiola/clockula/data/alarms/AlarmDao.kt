package de.jeanlucmakiola.clockula.data.alarms

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute, id")
    abstract fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    abstract fun observeById(id: Long): Flow<AlarmEntity?>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    abstract suspend fun findById(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE enabled = 1 ORDER BY hour, minute, id")
    abstract suspend fun enabled(): List<AlarmEntity>

    @Insert
    abstract suspend fun insert(alarm: AlarmEntity): Long

    /** Inserts with the row's own id; -1 when that id is taken, which writes nothing. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertIfAbsent(alarm: AlarmEntity): Long

    @Update
    abstract suspend fun update(alarm: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("UPDATE alarms SET enabled = :enabled, updated_at = :updatedAt WHERE id = :id")
    abstract suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long)

    @Query("UPDATE alarms SET skip_next_occurrence = :skip, updated_at = :updatedAt WHERE id = :id")
    abstract suspend fun setSkipNextOccurrence(id: Long, skip: Boolean, updatedAt: Long)

    /**
     * Reads the row, applies [transform] and writes the result back inside one
     * transaction. A missing row, or a null result, writes nothing. [transform]
     * must be pure and must not touch the database.
     */
    @Transaction
    open suspend fun updateWithin(id: Long, transform: (AlarmEntity) -> AlarmEntity?) {
        val current = findById(id) ?: return
        val next = transform(current) ?: return
        update(next)
    }
}
