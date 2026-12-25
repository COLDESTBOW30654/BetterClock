package de.jeanlucmakiola.clockula.data.repeat

import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
import kotlinx.coroutines.flow.Flow

interface RepeatTemplateRepository {
    fun templates(): Flow<List<RepeatTemplate>>
    suspend fun all(): List<RepeatTemplate>
    suspend fun find(id: Long): RepeatTemplate?
    suspend fun create(name: String, root: RepeatCondition): Long
    suspend fun update(id: Long, name: String, root: RepeatCondition)
    suspend fun delete(id: Long)
}

