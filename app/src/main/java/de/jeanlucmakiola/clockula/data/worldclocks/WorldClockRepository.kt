package de.jeanlucmakiola.clockula.data.worldclocks

import de.jeanlucmakiola.clockula.domain.WorldClock
import kotlinx.coroutines.flow.Flow

interface WorldClockRepository {
    fun worldClocks(): Flow<List<WorldClock>>

    /** Idempotent. Throws [IllegalArgumentException] for a blank or non-IANA id. */
    suspend fun add(zoneId: String, label: String? = null): Long

    /** Blank normalises to null. */
    suspend fun setLabel(id: Long, label: String?)

    suspend fun remove(id: Long)

    suspend fun reorder(idsInOrder: List<Long>)
}
