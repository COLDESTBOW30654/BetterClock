package de.jeanlucmakiola.clockula.domain.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What an Undo puts back: everything as it was, except a finished timer's ring. */
class TimerDeletionTest {

    private val now = 1_000.seconds

    @Test
    fun `a running timer comes back with its anchors, still counting`() {
        val timer = runningTimerWith(left = 2.minutes, elapsedNow = now, wallNow = T0, label = "Tea", sortOrder = 3)

        assertThat(TimerDeletion.snapshot(timer, now, T0)).isEqualTo(timer)
    }

    @Test
    fun `paused and idle timers come back as they were`() {
        val paused = pausedTimer(remaining = 90.seconds)
        val idle = idleTimer(duration = 10.minutes)

        assertThat(listOf(TimerDeletion.snapshot(paused, now, T0), TimerDeletion.snapshot(idle, now, T0)))
            .containsExactly(paused, idle)
            .inOrder()
    }

    @Test
    fun `a finished timer comes back reset, not ringing`() {
        val timer = expiredTimer(duration = 5.minutes, label = "Eggs")

        assertThat(TimerDeletion.snapshot(timer, now, T0)).isEqualTo(idleTimer(duration = 5.minutes, label = "Eggs"))
    }

    @Test
    fun `a running timer already past its end counts as finished`() {
        val timer = runningTimerWith(left = 1.minutes, elapsedNow = now - 2.minutes, wallNow = T0)

        assertThat(TimerDeletion.snapshot(timer, now, T0)).isEqualTo(idleTimer())
    }

    @Test
    fun `a finished transient timer has nothing to come back as`() {
        assertThat(TimerDeletion.snapshot(expiredTimer(deleteAfterUse = true), now, T0)).isNull()
    }
}
