package de.jeanlucmakiola.clockula.data.worldclocks

import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.Zones
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorldClockRepositoryImpl @Inject constructor(
    private val dao: WorldClockDao,
) : WorldClockRepository {

    override fun worldClocks(): Flow<List<WorldClock>> = dao.observeAll().map(WorldClockMapper::toDomain)

    /**
     * `zone_id` is unique, so adding a zone the user already has returns the row
     * they already have rather than failing or duplicating it. The lookup and
     * the insert are one transaction in the DAO, so the id that comes back is
     * always a row that exists.
     */
    override suspend fun add(zoneId: String, label: String?): Long {
        val normalised = requireNotNull(Zones.normalise(zoneId)) { "not an IANA zone id: $zoneId" }
        return dao.addIfAbsent(normalised, label?.takeIf { it.isNotBlank() })
    }

    override suspend fun setLabel(id: Long, label: String?) =
        dao.setLabel(id, label?.takeIf { it.isNotBlank() })

    override suspend fun remove(id: Long) = dao.deleteById(id)

    /**
     * An id the list names but the table no longer holds is dropped before the
     * numbering, so a stale drag-and-drop leaves the survivors at 0..n-1 rather
     * than with a hole where the deleted row used to be.
     */
    override suspend fun reorder(idsInOrder: List<Long>) {
        val known = dao.observeAll().first().mapTo(HashSet()) { it.id }
        dao.reorder(idsInOrder.filter { it in known })
    }
}
