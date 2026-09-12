package de.jeanlucmakiola.clockula.ui.timers

import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/** The repository, both clocks and the ticker, combined into the list's rows. */
@Singleton
internal class TimerListSource @Inject constructor(
    private val timers: TimerRepository,
    private val elapsed: ElapsedRealtimeClock,
    private val wall: WallClock,
    private val ticker: Ticker,
) {
    /** Distinct-until-changed; the cadence is one second — the readout's own resolution. */
    fun rows(): Flow<List<TimerRowState>> =
        combine(timers.timers(), ticker.ticks(TimersDefaults.ReadoutTick)) { rows, _ ->
            // Both clocks read once per emission, and the arithmetic is the
            // domain's: the screen re-derives none of it (M5 D8).
            TimerListRows.from(rows, elapsed.elapsedRealtime(), wall.now())
        }.distinctUntilChanged()
}
