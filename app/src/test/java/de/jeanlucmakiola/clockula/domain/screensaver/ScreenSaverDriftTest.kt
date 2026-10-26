package de.jeanlucmakiola.clockula.domain.screensaver

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Issue #25: the clock moves once a minute, everywhere on screen, and stays put within the minute. */
class ScreenSaverDriftTest {

    private val start = Instant.parse("2026-10-22T22:00:00Z")

    /** A night's worth of minutes. */
    private val night = (0 until 8 * 60).map { start + it.minutes }

    @Test
    fun `every position is inside the free space`() {
        for (minute in night) {
            val position = ScreenSaverDrift.positionAt(minute)
            assertThat(position.x).isAtLeast(0f)
            assertThat(position.x).isAtMost(1f)
            assertThat(position.y).isAtLeast(0f)
            assertThat(position.y).isAtMost(1f)
        }
    }

    @Test
    fun `the clock holds its spot for the whole minute`() {
        val atStart = ScreenSaverDrift.positionAt(start)

        assertThat(ScreenSaverDrift.positionAt(start + 1.seconds)).isEqualTo(atStart)
        assertThat(ScreenSaverDrift.positionAt(start + 59.seconds)).isEqualTo(atStart)
    }

    @Test
    fun `the clock moves when the minute changes`() {
        val moves = night.zipWithNext().count { (a, b) ->
            ScreenSaverDrift.positionAt(a) != ScreenSaverDrift.positionAt(b)
        }

        assertThat(moves).isEqualTo(night.size - 1)
    }

    @Test
    fun `over a night the clock visits every part of the screen`() {
        // A 3 x 3 grid over the free space: a drift that never left one band
        // would burn that band in as surely as a clock that never moved.
        val cells = night.map {
            val position = ScreenSaverDrift.positionAt(it)
            (position.x * 2.999f).toInt() to (position.y * 2.999f).toInt()
        }.toSet()

        assertThat(cells).hasSize(9)
    }

    @Test
    fun `consecutive minutes are not walked in a line`() {
        // A plain modulo would step the same distance every minute.
        val steps = night.zipWithNext().map { (a, b) ->
            ScreenSaverDrift.positionAt(b).x - ScreenSaverDrift.positionAt(a).x
        }
        val distinct = steps.map { (it * 100).toInt() }.toSet()

        assertThat(distinct.size).isGreaterThan(50)
        assertThat(steps.count { abs(it) > 0.2f }).isGreaterThan(night.size / 4)
    }

    @Test
    fun `a minute before the epoch still lands on screen`() {
        val position = ScreenSaverDrift.positionAt(Instant.fromEpochSeconds(-61))

        assertThat(position.x).isAtLeast(0f)
        assertThat(position.x).isAtMost(1f)
        assertThat(position.y).isAtLeast(0f)
        assertThat(position.y).isAtMost(1f)
        assertThat(position).isEqualTo(ScreenSaverDrift.positionAt(Instant.fromEpochSeconds(-120)))
    }
}
