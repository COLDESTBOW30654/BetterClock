package de.jeanlucmakiola.clockula.domain.tile

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class QuickTimerTileModelTest {

    @Test
    fun `nothing started is at rest on its duration, and a tap starts`() {
        val model = QuickTimerTilePresenter.present(5.minutes, null, listOf(runningTimerWith(id = 1, left = 1.minutes)), Duration.ZERO, T0)

        assertThat(model).isEqualTo(QuickTimerTileModel.AtRest(5.minutes))
        assertThat(model.action).isEqualTo(QuickTimerTileAction.START)
    }

    @Test
    fun `its own running timer shows when it ends, on the wall clock`() {
        val timers = listOf(runningTimerWith(id = 1, left = 1.minutes), runningTimerWith(id = 2, left = 90.seconds))

        val model = QuickTimerTilePresenter.present(5.minutes, 2L, timers, Duration.ZERO, T0)

        assertThat(model).isEqualTo(QuickTimerTileModel.Running(2L, T0 + 90.seconds))
        assertThat(model.action).isEqualTo(QuickTimerTileAction.RESET)
    }

    @Test
    fun `paused shows what is left, and a tap resets`() {
        val model = QuickTimerTilePresenter.present(5.minutes, 1L, listOf(pausedTimer(id = 1, remaining = 2.minutes)), Duration.ZERO, T0)

        assertThat(model).isEqualTo(QuickTimerTileModel.Paused(1L, 2.minutes))
        assertThat(model.action).isEqualTo(QuickTimerTileAction.RESET)
    }

    @Test
    fun `expired is done, and a tap resets`() {
        val model = QuickTimerTilePresenter.present(5.minutes, 1L, listOf(expiredTimer(id = 1)), Duration.ZERO, T0)

        assertThat(model).isEqualTo(QuickTimerTileModel.Expired(1L))
        assertThat(model.action).isEqualTo(QuickTimerTileAction.RESET)
    }

    @Test
    fun `a deleted or idle timer is back at rest`() {
        assertThat(QuickTimerTilePresenter.present(3.minutes, 1L, emptyList(), Duration.ZERO, T0))
            .isEqualTo(QuickTimerTileModel.AtRest(3.minutes))
        assertThat(QuickTimerTilePresenter.present(3.minutes, 1L, listOf(idleTimer(id = 1)), Duration.ZERO, T0))
            .isEqualTo(QuickTimerTileModel.AtRest(3.minutes))
    }
}
