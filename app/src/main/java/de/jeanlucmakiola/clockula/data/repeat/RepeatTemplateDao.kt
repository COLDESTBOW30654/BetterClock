package de.jeanlucmakiola.clockula.data.repeat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class RepeatTemplateDao {
    @Query("SELECT * FROM repeat_templates ORDER BY updated_at DESC, id DESC")
    abstract fun observeAll(): Flow<List<RepeatTemplateEntity>>

    @Query("SELECT * FROM repeat_templates ORDER BY updated_at DESC, id DESC")
    abstract suspend fun all(): List<RepeatTemplateEntity>

    @Query("SELECT * FROM repeat_templates WHERE id = :id LIMIT 1")
    abstract suspend fun findById(id: Long): RepeatTemplateEntity?

    @Insert
    abstract suspend fun insert(entity: RepeatTemplateEntity): Long

    @Insert
    abstract suspend fun insertAll(entities: List<RepeatTemplateEntity>)

    @Update
    abstract suspend fun update(entity: RepeatTemplateEntity)

    @Query("DELETE FROM repeat_templates WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("DELETE FROM repeat_templates")
    abstract suspend fun deleteAll()
}

