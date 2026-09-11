package de.jeanlucmakiola.clockula.data.worldclocks

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.isKnownZone
import de.jeanlucmakiola.clockula.testing.worldClockEntity
import org.junit.jupiter.api.Test

class WorldClockMapperTest {

    @Test
    fun `a row maps field by field`() {
        val clock = WorldClockMapper.toDomain(worldClockEntity())

        assertThat(clock).isEqualTo(WorldClock(3L, "Europe/Berlin", "Home", 2))
    }

    @Test
    fun `a row round-trips through the domain model`() {
        val entity = worldClockEntity()

        assertThat(WorldClockMapper.toEntity(WorldClockMapper.toDomain(entity))).isEqualTo(entity)
    }

    @Test
    fun `a blank label reads as absent`() {
        assertThat(WorldClockMapper.toDomain(worldClockEntity().copy(label = "")).label).isNull()
        assertThat(WorldClockMapper.toDomain(worldClockEntity().copy(label = "   ")).label).isNull()
    }

    @Test
    fun `a zone id the device no longer knows is preserved, not blanked`() {
        val entity = worldClockEntity().copy(zoneId = "Mars/Phobos")

        assertThat(WorldClockMapper.toDomain(entity).zoneId).isEqualTo("Mars/Phobos")
    }

    @Test
    fun `isKnownZone reflects the device tzdata`() {
        assertThat(WorldClock(1L, "Europe/Berlin", null, 0).isKnownZone).isTrue()
        assertThat(WorldClock(1L, "Mars/Phobos", null, 0).isKnownZone).isFalse()
    }
}
