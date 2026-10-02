package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.seconds

class StopwatchWidgetModelTest {

    @Test
    fun `idle reads zero with no laps`() {
        val model = StopwatchWidgetPresenter.present(StopwatchRun(), elapsedRealtime = 10.seconds, lapCount = 0)

        assertThat(model.mode).isEqualTo(StopwatchState.IDLE)
        assertThat(model.elapsed).isEqualTo(kotlin.time.Duration.ZERO)
        assertThat(model.lapCount).isEqualTo(0)
    }

    @Test
    fun `running reads the live elapsed value`() {
        val run = StopwatchRun(state = StopwatchState.RUNNING, startedAtElapsedRealtime = 5.seconds)

        val model = StopwatchWidgetPresenter.present(run, elapsedRealtime = 17.seconds, lapCount = 2)

        assertThat(model.mode).isEqualTo(StopwatchState.RUNNING)
        assertThat(model.elapsed).isEqualTo(12.seconds)
        assertThat(model.lapCount).isEqualTo(2)
    }

    @Test
    fun `paused reads the banked accumulated value regardless of elapsed realtime`() {
        val run = StopwatchRun(state = StopwatchState.PAUSED, accumulated = 90.seconds)

        val model = StopwatchWidgetPresenter.present(run, elapsedRealtime = 500.seconds, lapCount = 3)

        assertThat(model.mode).isEqualTo(StopwatchState.PAUSED)
        assertThat(model.elapsed).isEqualTo(90.seconds)
        assertThat(model.lapCount).isEqualTo(3)
    }

    @Test
    fun `a stale running anchor reads paused at the banked value`() {
        val run = StopwatchRun(state = StopwatchState.RUNNING, accumulated = 30.seconds, startedAtElapsedRealtime = null)

        val model = StopwatchWidgetPresenter.present(run, elapsedRealtime = 40.seconds, lapCount = 0)

        assertThat(model.mode).isEqualTo(StopwatchState.PAUSED)
        assertThat(model.elapsed).isEqualTo(30.seconds)
    }
}
