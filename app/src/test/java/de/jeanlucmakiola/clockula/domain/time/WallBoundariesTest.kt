package de.jeanlucmakiola.clockula.domain.time

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The aligned cadence's arithmetic: always in `(0, unit]`, so never a spin. */
class WallBoundariesTest {

    /** 2023-11-14T22:13:20Z: on a whole second, twenty seconds into its minute. */
    private val onASecond: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)

    @Test
    fun `mid-second waits for the rest of that second`() {
        val now = onASecond + 250.milliseconds

        assertThat(WallBoundaries.untilNext(now, 1.seconds)).isEqualTo(750.milliseconds)
    }

    @Test
    fun `exactly on a boundary waits a whole unit rather than none`() {
        assertThat(WallBoundaries.untilNext(onASecond, 1.seconds)).isEqualTo(1.seconds)
    }

    @Test
    fun `a minute boundary is the next whole minute, not sixty seconds on`() {
        assertThat(WallBoundaries.untilNext(onASecond, 1.minutes)).isEqualTo(40.seconds)
    }

    @Test
    fun `one millisecond short of a boundary waits that millisecond`() {
        val now = onASecond - 1.milliseconds

        assertThat(WallBoundaries.untilNext(now, 1.seconds)).isEqualTo(1.milliseconds)
    }

    @Test
    fun `before the epoch still lands on a boundary`() {
        val now = Instant.fromEpochMilliseconds(-250L)

        assertThat(WallBoundaries.untilNext(now, 1.seconds)).isEqualTo(250.milliseconds)
    }

    @Test
    fun `waking where it says lands on a boundary`() {
        val now = onASecond + 12_345.milliseconds
        val woken = now + WallBoundaries.untilNext(now, 1.minutes)

        assertThat(woken.toEpochMilliseconds() % 60_000L).isEqualTo(0L)
        assertThat(woken > now).isTrue()
    }

    @Test
    fun `a unit under a millisecond is refused`() {
        assertThrows<IllegalArgumentException> { WallBoundaries.untilNext(onASecond, Duration.ZERO) }
    }
}
