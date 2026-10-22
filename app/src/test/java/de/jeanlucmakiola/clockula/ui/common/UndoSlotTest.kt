package de.jeanlucmakiola.clockula.ui.common

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Claim once, newer replaces older, and an offer nobody saw in time goes stale. */
class UndoSlotTest {

    private val clock = FakeElapsedRealtimeClock()
    private val slot = UndoSlot<String>(clock)

    @Test
    fun `an offer is taken exactly once`() {
        slot.offer("07:00")

        assertThat(listOf(slot.take("07:00"), slot.take("07:00"), slot.pending.value))
            .isEqualTo(listOf(true, false, null))
    }

    @Test
    fun `a stale answer cannot take a newer offer`() {
        slot.offer("07:00")
        slot.offer("09:00")

        assertThat(slot.take("07:00") to slot.pending.value).isEqualTo(false to "09:00")
    }

    @Test
    fun `an offer is fresh across a rotation and stale long after`() {
        slot.offer("07:00")
        clock.advance(5.seconds)
        val fresh = slot.isStale("07:00")
        clock.advance(10.minutes)

        assertThat(fresh to slot.isStale("07:00")).isEqualTo(false to true)
    }

    @Test
    fun `an offer already on screen never goes stale`() {
        slot.offer("07:00")
        slot.markShown("07:00")
        clock.advance(10.minutes)

        assertThat(slot.isStale("07:00")).isFalse()
    }
}
