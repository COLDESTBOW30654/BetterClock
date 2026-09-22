package de.jeanlucmakiola.clockula.data.stopwatch

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LapDao {
    @Query("SELECT * FROM stopwatch_laps ORDER BY lap_index")
    abstract fun observeAll(): Flow<List<LapEntity>>

    @Query("SELECT COUNT(*) FROM stopwatch_laps")
    abstract suspend fun count(): Int

    @Query("SELECT * FROM stopwatch_laps ORDER BY lap_index DESC LIMIT 1")
    abstract suspend fun latest(): LapEntity?

    @Insert
    abstract suspend fun insert(lap: LapEntity): Long

    @Query("DELETE FROM stopwatch_laps")
    abstract suspend fun deleteAll()

    /**
     * Appends a lap at [cumulativeMillis], deriving its 1-based index and its
     * split from the previous lap. Transactional so two concurrent laps cannot
     * collide on the unique lap_index.
     */
    @Transaction
    open suspend fun appendLap(cumulativeMillis: Long): LapEntity {
        val previous = latest()
        val entity = LapEntity(
            lapIndex = (previous?.lapIndex ?: 0) + 1,
            splitMillis = (cumulativeMillis - (previous?.cumulativeMillis ?: 0L)).coerceAtLeast(0L),
            cumulativeMillis = cumulativeMillis.coerceAtLeast(0L),
        )
        val id = insert(entity)
        return entity.copy(id = id)
    }
}
