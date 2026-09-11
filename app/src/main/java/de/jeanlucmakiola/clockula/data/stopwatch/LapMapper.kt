package de.jeanlucmakiola.clockula.data.stopwatch

import de.jeanlucmakiola.clockula.domain.Lap
import kotlin.time.Duration.Companion.milliseconds

object LapMapper {
    fun toDomain(entity: LapEntity): Lap = Lap(
        index = entity.lapIndex,
        split = entity.splitMillis.coerceAtLeast(0L).milliseconds,
        cumulative = entity.cumulativeMillis.coerceAtLeast(0L).milliseconds,
    )

    fun toDomain(entities: List<LapEntity>): List<Lap> = entities.map(::toDomain)
}
