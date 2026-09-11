package de.jeanlucmakiola.clockula.data.worldclocks

import de.jeanlucmakiola.clockula.domain.WorldClock

object WorldClockMapper {
    /**
     * A zone id the device no longer knows is passed through untouched —
     * `WorldClock.isKnownZone` says so and M8 shows the row as broken. Blanking
     * it here would silently lose what the user chose.
     */
    fun toDomain(entity: WorldClockEntity): WorldClock = WorldClock(
        id = entity.id,
        zoneId = entity.zoneId,
        label = entity.label?.takeIf { it.isNotBlank() },
        sortOrder = entity.sortOrder,
    )

    fun toDomain(entities: List<WorldClockEntity>): List<WorldClock> = entities.map(::toDomain)

    fun toEntity(clock: WorldClock): WorldClockEntity = WorldClockEntity(
        id = clock.id,
        zoneId = clock.zoneId,
        label = clock.label,
        sortOrder = clock.sortOrder,
    )
}
