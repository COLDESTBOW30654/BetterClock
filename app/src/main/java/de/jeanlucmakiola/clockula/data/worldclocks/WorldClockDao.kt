package de.jeanlucmakiola.clockula.data.worldclocks

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class WorldClockDao {
    @Query("SELECT * FROM world_clocks ORDER BY sort_order, id")
    abstract fun observeAll(): Flow<List<WorldClockEntity>>

    @Query("SELECT * FROM world_clocks WHERE zone_id = :zoneId LIMIT 1")
    abstract suspend fun findByZoneId(zoneId: String): WorldClockEntity?

    @Query("SELECT MAX(sort_order) FROM world_clocks")
    abstract suspend fun maxSortOrder(): Int?

    /** Returns -1 on a `zone_id` conflict. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(clock: WorldClockEntity): Long

    @Query("UPDATE world_clocks SET label = :label WHERE id = :id")
    abstract suspend fun setLabel(id: Long, label: String?)

    @Query("UPDATE world_clocks SET sort_order = :sortOrder WHERE id = :id")
    abstract suspend fun setSortOrder(id: Long, sortOrder: Int)

    @Query("DELETE FROM world_clocks WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    /**
     * The idempotent add, as one transaction: look the zone up, and only insert
     * it — at the next sort order — when it really is absent. Doing the lookup,
     * the sort-order read and the insert in one transaction means no other
     * writer can slip a row in, or delete the row that won, between them, so
     * the id this returns is always a row that exists and never the insert
     * sentinel.
     */
    @Transaction
    open suspend fun addIfAbsent(zoneId: String, label: String?): Long {
        findByZoneId(zoneId)?.let { return it.id }
        val id = insert(
            WorldClockEntity(zoneId = zoneId, label = label, sortOrder = (maxSortOrder() ?: -1) + 1),
        )
        if (id != -1L) return id
        // Belt and braces: -1 means the unique index rejected the insert, which
        // the lookup above has just ruled out for this transaction.
        return findByZoneId(zoneId)?.id
            ?: error("world clock for $zoneId was neither inserted nor found")
    }

    @Transaction
    open suspend fun reorder(idsInOrder: List<Long>) {
        idsInOrder.forEachIndexed { index, id -> setSortOrder(id, index) }
    }
}
