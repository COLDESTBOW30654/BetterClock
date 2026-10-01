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

class TimerWidgetModelTest {

    @Test
    fun `no timers at all is empty`() {
        val model = TimerWidgetPresenter.present(emptyList(), Duration.ZERO, T0)

        assertThat(model.items).isEmpty()
    }

    @Test
    fun `every timer idle is also empty`() {
        val timers = listOf(idleTimer(id = 1), idleTimer(id = 2))

        val model = TimerWidgetPresenter.present(timers, Duration.ZERO, T0)

        assertThat(model.items).isEmpty()
    }

    @Test
    fun `an expired timer outranks a running one`() {
        val timers = listOf(
            runningTimerWith(id = 1, left = 1.minutes),
            expiredTimer(id = 2),
        )

        val model = TimerWidgetPresenter.present(timers, Duration.ZERO, T0)

        assertThat(model.items.first().id).isEqualTo(2L)
        assertThat(model.items.first().mode).isEqualTo(TimerMode.EXPIRED)
    }

    @Test
    fun `at most three timers are shown, in subject order`() {
        val timers = (1..5L).map { id -> expiredTimer(id = id) }

        val model = TimerWidgetPresenter.present(timers, Duration.ZERO, T0)

        assertThat(model.items).hasSize(TimerWidgetPresenter.MAX_ITEMS)
    }

    @Test
    fun `a paused timer keeps its remaining and endsAtWallClock is null`() {
        val timers = listOf(pausedTimer(id = 1, remaining = 90.minutes))

        val model = TimerWidgetPresenter.present(timers, Duration.ZERO, T0)

        val item = model.items.single()
        assertThat(item.mode).isEqualTo(TimerMode.PAUSED)
        assertThat(item.remaining).isEqualTo(90.minutes)
        assertThat(item.endsAtWallClock).isNull()
    }

    @Test
    fun `a running timer carries its wall-clock end, for the widget's chronometer`() {
        val timers = listOf(runningTimerWith(id = 1, left = 10.minutes, wallNow = T0))

        val model = TimerWidgetPresenter.present(timers, Duration.ZERO, T0)

        val item = model.items.single()
        assertThat(item.mode).isEqualTo(TimerMode.RUNNING)
        assertThat(item.endsAtWallClock).isEqualTo(T0 + 10.minutes)
    }
}
