package de.jeanlucmakiola.clockula.data.time

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The ticker is nothing but `delay`, which is why it is injected: under
 * `runTest`'s virtual clock five seconds of it cost nothing. It emits once
 * immediately so a subscriber is never blank for a cadence.
 */
class RealTickerTest {

    private val wallClock = FakeWallClock()

    private val ticker = RealTicker(wallClock)

    /** 2023-11-14T22:13:20Z: on a whole second, twenty seconds into its minute. */
    private val onASecond: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)

    /** Lets virtual time pass with the wall clock moving in step, as a real one would. */
    private fun TestScope.advanceBoth(by: kotlin.time.Duration) {
        advanceTimeBy(by)
        wallClock.advance(by)
        runCurrent()
    }

    @Test
    fun `the first tick arrives immediately`() = runTest {
        var ticks = 0
        backgroundScope.launch { ticker.ticks(1.seconds).collect { ticks++ } }

        runCurrent()

        assertThat(ticks).isEqualTo(1)
    }

    @Test
    fun `a second tick arrives one period later`() = runTest {
        var ticks = 0
        backgroundScope.launch { ticker.ticks(1.seconds).collect { ticks++ } }
        runCurrent()

        advanceTimeBy(1.seconds)
        runCurrent()

        assertThat(ticks).isEqualTo(2)
    }

    @Test
    fun `five seconds is one immediate tick and five periodic ones`() = runTest {
        var ticks = 0
        backgroundScope.launch { ticker.ticks(1.seconds).collect { ticks++ } }
        runCurrent()

        advanceTimeBy(5.seconds)
        runCurrent()

        assertThat(ticks).isEqualTo(6)
    }

    @Test
    fun `each collector gets its own cadence`() = runTest {
        var slow = 0
        var fast = 0
        backgroundScope.launch { ticker.ticks(1.seconds).collect { slow++ } }
        backgroundScope.launch { ticker.ticks(200.milliseconds).collect { fast++ } }
        runCurrent()

        advanceTimeBy(1.seconds)
        runCurrent()

        assertThat(slow to fast).isEqualTo(2 to 6)
    }

    @Test
    fun `a collector that has seen enough can walk away`() = runTest {
        val ticks = ticker.ticks(1.seconds).take(3).toList()

        assertThat(ticks).hasSize(3)
    }

    // --- aligned ---

    @Test
    fun `an aligned tick arrives immediately, then on the next whole second`() = runTest {
        wallClock.instant = onASecond + 300.milliseconds
        var ticks = 0
        backgroundScope.launch { ticker.alignedTicks(1.seconds).collect { ticks++ } }
        runCurrent()
        assertThat(ticks).isEqualTo(1)

        advanceBoth(699.milliseconds)
        assertThat(ticks).isEqualTo(1)

        advanceBoth(1.milliseconds)
        assertThat(ticks).isEqualTo(2)

        advanceBoth(1.seconds)
        assertThat(ticks).isEqualTo(3)
    }

    @Test
    fun `a minute cadence wakes on the minute and not in between`() = runTest {
        wallClock.instant = onASecond
        var ticks = 0
        backgroundScope.launch { ticker.alignedTicks(1.minutes).collect { ticks++ } }
        runCurrent()

        advanceBoth(39.seconds)
        assertThat(ticks).isEqualTo(1)

        advanceBoth(1.seconds)
        assertThat(ticks).isEqualTo(2)

        advanceBoth(59.seconds)
        assertThat(ticks).isEqualTo(2)
    }

    @Test
    fun `a wall clock set mid-wait is caught up on the next boundary`() = runTest {
        wallClock.instant = onASecond
        var ticks = 0
        backgroundScope.launch { ticker.alignedTicks(1.seconds).collect { ticks++ } }
        runCurrent()

        // The user sets the clock a quarter-second on while the ticker waits.
        wallClock.advance(250.milliseconds)
        advanceBoth(1.seconds)
        assertThat(ticks).isEqualTo(2)

        // Re-measured from the new wall clock: three quarters to the boundary.
        advanceBoth(750.milliseconds)
        assertThat(ticks).isEqualTo(3)
    }
}
