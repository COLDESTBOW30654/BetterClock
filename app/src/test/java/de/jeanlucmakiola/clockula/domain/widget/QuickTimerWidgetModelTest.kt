package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class QuickTimerWidgetModelTest {

    @Test
    fun `no started timer is at rest`() {
        val model = QuickTimerWidgetPresenter.present(5.minutes, null, listOf(runningTimerWith(id = 1, left = 1.minutes)), Duration.ZERO, T0)

        assertThat(model.active).isNull()
        assertThat(model.duration).isEqualTo(5.minutes)
    }

    @Test
    fun `its own running timer is active`() {
        val timers = listOf(runningTimerWith(id = 1, left = 1.minutes), runningTimerWith(id = 2, left = 3.minutes))

        val model = QuickTimerWidgetPresenter.present(5.minutes, 2L, timers, Duration.ZERO, T0)

        assertThat(model.active?.id).isEqualTo(2L)
        assertThat(model.active?.mode).isEqualTo(TimerMode.RUNNING)
    }

    @Test
    fun `paused and expired stay active`() {
        assertThat(QuickTimerWidgetPresenter.present(5.minutes, 1L, listOf(pausedTimer(id = 1)), Duration.ZERO, T0).active?.mode)
            .isEqualTo(TimerMode.PAUSED)
        assertThat(QuickTimerWidgetPresenter.present(5.minutes, 1L, listOf(expiredTimer(id = 1)), Duration.ZERO, T0).active?.mode)
            .isEqualTo(TimerMode.EXPIRED)
    }

    @Test
    fun `a deleted or idle timer is back at rest`() {
        assertThat(QuickTimerWidgetPresenter.present(5.minutes, 1L, emptyList(), Duration.ZERO, T0).active).isNull()
        assertThat(QuickTimerWidgetPresenter.present(5.minutes, 1L, listOf(idleTimer(id = 1)), Duration.ZERO, T0).active).isNull()
    }
}
