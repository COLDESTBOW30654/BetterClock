package de.jeanlucmakiola.clockula.data.repeat

import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Instant

@Singleton
class RepeatTemplateRepositoryImpl @Inject constructor(
    private val dao: RepeatTemplateDao,
    private val wallClock: WallClock,
) : RepeatTemplateRepository {

    override fun templates(): Flow<List<RepeatTemplate>> =
        dao.observeAll().map { rows -> rows.mapNotNull(::toDomain) }

    override suspend fun all(): List<RepeatTemplate> =
        dao.all().mapNotNull(::toDomain)

    override suspend fun find(id: Long): RepeatTemplate? =
        dao.findById(id)?.let(::toDomain)

    override suspend fun create(name: String, root: RepeatCondition): Long {
        val now = wallClock.now().toEpochMilliseconds()
        return dao.insert(
            RepeatTemplateEntity(
                name = name.trim(),
                ruleJson = RepeatRuleCodec.encodeCondition(root),
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    override suspend fun update(id: Long, name: String, root: RepeatCondition) {
        val current = dao.findById(id) ?: return
        val now = wallClock.now().toEpochMilliseconds()
        dao.update(
            current.copy(
                name = name.trim(),
                ruleJson = RepeatRuleCodec.encodeCondition(root),
                updatedAt = now,
            ),
        )
    }

    override suspend fun delete(id: Long) = dao.deleteById(id)

    private fun toDomain(entity: RepeatTemplateEntity): RepeatTemplate? {
        val root = RepeatRuleCodec.decodeCondition(entity.ruleJson) ?: return null
        return RepeatTemplate(
            id = entity.id,
            name = entity.name,
            root = root,
            createdAt = Instant.fromEpochMilliseconds(entity.createdAt),
            updatedAt = Instant.fromEpochMilliseconds(entity.updatedAt),
        )
    }
}

