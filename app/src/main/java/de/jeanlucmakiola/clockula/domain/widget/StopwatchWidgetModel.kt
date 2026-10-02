package de.jeanlucmakiola.clockula.domain.widget

import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchReadings
import kotlin.time.Duration

/** What the stopwatch widget shows: the live [mode] and [elapsed], plus how many laps are banked. */
data class StopwatchWidgetModel(
    val mode: StopwatchState,
    val elapsed: Duration,
    val lapCount: Int,
)

object StopwatchWidgetPresenter {

    /** Pure; mirrors `StopwatchReadings.of` — the same "now" every other stopwatch surface reads. */
    fun present(run: StopwatchRun, elapsedRealtime: Duration, lapCount: Int): StopwatchWidgetModel {
        val reading = StopwatchReadings.of(run, elapsedRealtime)
        return StopwatchWidgetModel(mode = reading.mode, elapsed = reading.elapsed, lapCount = lapCount)
    }
}
