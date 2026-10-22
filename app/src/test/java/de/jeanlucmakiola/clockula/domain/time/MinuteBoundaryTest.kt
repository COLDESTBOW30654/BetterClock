package de.jeanlucmakiola.clockula.domain.time

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class MinuteBoundaryTest {

    private val minute = Instant.parse("2026-10-22T22:15:00Z")

    @Test
    fun `mid-minute waits for the rest of it`() {
        assertThat(MinuteBoundary.untilNext(minute + 20.seconds)).isEqualTo(40.seconds)
    }

    @Test
    fun `just before the boundary waits only for the boundary`() {
        assertThat(MinuteBoundary.untilNext(minute + 59_999.milliseconds)).isEqualTo(1.milliseconds)
    }

    @Test
    fun `exactly on the boundary waits a whole minute, never zero`() {
        assertThat(MinuteBoundary.untilNext(minute)).isEqualTo(1.minutes)
    }

    @Test
    fun `before the epoch still counts to the next boundary`() {
        assertThat(MinuteBoundary.untilNext(Instant.fromEpochMilliseconds(-1_000))).isEqualTo(1.seconds)
    }
}
