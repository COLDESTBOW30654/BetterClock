package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateRepository
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Instant

class FakeRepeatTemplateRepository : RepeatTemplateRepository {
    private val items = MutableStateFlow<List<RepeatTemplate>>(emptyList())
    private var nextId = 1L

    override fun templates(): Flow<List<RepeatTemplate>> = items

    override suspend fun all(): List<RepeatTemplate> = items.value

    override suspend fun find(id: Long): RepeatTemplate? = items.value.firstOrNull { it.id == id }

    override suspend fun create(name: String, root: RepeatCondition): Long {
        val id = nextId++
        val now = Instant.fromEpochMilliseconds(0)
        items.value = items.value + RepeatTemplate(id, name.trim(), root, now, now)
        return id
    }

    override suspend fun update(id: Long, name: String, root: RepeatCondition) {
        items.value = items.value.map {
            if (it.id == id) it.copy(name = name.trim(), root = root) else it
        }
    }

    override suspend fun delete(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }
}

