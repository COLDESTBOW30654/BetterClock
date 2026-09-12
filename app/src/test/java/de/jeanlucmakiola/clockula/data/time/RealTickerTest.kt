package de.jeanlucmakiola.clockula.data.time

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The ticker is nothing but `delay`, which is why it is injected: under
 * `runTest`'s virtual clock five seconds of it cost nothing. It emits once
 * immediately so a subscriber is never blank for a cadence.
 */
class RealTickerTest {

    private val ticker = RealTicker()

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
}
