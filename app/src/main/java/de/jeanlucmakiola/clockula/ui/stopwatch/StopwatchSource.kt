package de.jeanlucmakiola.clockula.ui.stopwatch

import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.Ticker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The repository, the clock and the ticker into one state (D9). */
@Singleton
internal class StopwatchSource @Inject constructor(
    private val stopwatch: StopwatchRepository,
    private val elapsed: ElapsedRealtimeClock,
    private val ticker: Ticker,
) {
    /**
     * Distinct-until-changed. Subscribes the ticker at
     * [StopwatchDefaults.ReadoutTick] **only while the stored state is RUNNING**;
     * otherwise exactly one emission (D9).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun state(): Flow<StopwatchUiState.Loaded> =
        combine(stopwatch.run(), stopwatch.laps(), ::Pair)
            .flatMapLatest { (run, laps) ->
                // The recorded rows and their best/worst emphasis depend on the
                // lap table alone, so they are derived once here and not sixty
                // times a second under the ticker.
                val recorded = StopwatchRows.recorded(laps)
                // A paused or idle stopwatch costs nothing: there is no ticker
                // under it at all, only the one emission its record earned.
                val ticks = if (run.state == StopwatchState.RUNNING) {
                    ticker.ticks(StopwatchDefaults.ReadoutTick)
                } else {
                    flowOf(Unit)
                }
                // The clock is read once per emission and the arithmetic is the
                // domain's: the screen re-derives none of it.
                ticks.map { StopwatchRows.fromRecorded(run, recorded, elapsed.elapsedRealtime()) }
            }
            // A record that says running while the reading does not move — a
            // stale anchor (D6) — collapses to one state rather than sixty a second.
            .distinctUntilChanged()
}
