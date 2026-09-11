package de.jeanlucmakiola.clockula.data.stopwatch

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.testing.lapEntity
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class LapMapperTest {

    @Test
    fun `a row maps field by field, without its row id`() {
        val lap = LapMapper.toDomain(lapEntity())

        assertThat(lap).isEqualTo(Lap(index = 3, split = 1_234.milliseconds, cumulative = 5_678.milliseconds))
    }

    @Test
    fun `a list maps in the order given`() {
        val entities = listOf(
            LapEntity(id = 1L, lapIndex = 1, splitMillis = 1_000L, cumulativeMillis = 1_000L),
            LapEntity(id = 2L, lapIndex = 2, splitMillis = 2_000L, cumulativeMillis = 3_000L),
            LapEntity(id = 3L, lapIndex = 3, splitMillis = 3_000L, cumulativeMillis = 6_000L),
        )

        val laps = LapMapper.toDomain(entities)

        assertThat(laps.map { it.index }).containsExactly(1, 2, 3).inOrder()
    }

    @Test
    fun `negative millis are clamped to zero`() {
        val lap = LapMapper.toDomain(lapEntity().copy(splitMillis = -1L, cumulativeMillis = -1L))

        assertThat(lap.split).isEqualTo(Duration.ZERO)
        assertThat(lap.cumulative).isEqualTo(Duration.ZERO)
    }

    @Test
    fun `an empty list maps to an empty list`() {
        assertThat(LapMapper.toDomain(emptyList())).isEmpty()
    }
}
