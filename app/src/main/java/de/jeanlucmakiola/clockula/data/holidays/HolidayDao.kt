package de.jeanlucmakiola.clockula.data.holidays

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class HolidayDao {
    @Query("SELECT * FROM holiday_entries ORDER BY epoch_day, source")
    abstract fun observeAll(): Flow<List<HolidayEntryEntity>>

    @Query("SELECT * FROM holiday_entries ORDER BY epoch_day, source")
    abstract suspend fun all(): List<HolidayEntryEntity>

    @Query("SELECT * FROM holiday_entries WHERE source = :source ORDER BY epoch_day")
    abstract suspend fun bySource(source: String): List<HolidayEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertAll(entries: List<HolidayEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entry: HolidayEntryEntity)

    @Query("DELETE FROM holiday_entries WHERE epoch_day = :epochDay AND source = :source")
    abstract suspend fun delete(epochDay: Long, source: String)

    @Query("DELETE FROM holiday_entries WHERE source = :source AND epoch_day BETWEEN :startEpochDay AND :endEpochDay")
    abstract suspend fun deleteRange(source: String, startEpochDay: Long, endEpochDay: Long)

    @Query("DELETE FROM holiday_entries WHERE source = :source")
    abstract suspend fun deleteBySource(source: String)

    @Transaction
    open suspend fun replaceYear(
        source: String,
        startEpochDay: Long,
        endEpochDay: Long,
        entries: List<HolidayEntryEntity>,
    ) {
        deleteRange(source, startEpochDay, endEpochDay)
        if (entries.isNotEmpty()) upsertAll(entries)
    }

    @Transaction
    open suspend fun replaceSource(source: String, entries: List<HolidayEntryEntity>) {
        deleteBySource(source)
        if (entries.isNotEmpty()) upsertAll(entries)
    }
}

