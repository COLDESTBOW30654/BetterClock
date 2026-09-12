package de.jeanlucmakiola.clockula.ui.shell

import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.live.LivePillSelector
import de.jeanlucmakiola.clockula.domain.live.LivePillState
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/** The two repositories and the ticker, combined into one pill state. */
@Singleton
internal class LivePillSource @Inject constructor(
    private val timers: TimerRepository,
    private val stopwatch: StopwatchRepository,
    private val elapsed: ElapsedRealtimeClock,
    private val wall: WallClock,
    private val ticker: Ticker,
) {
    /** Null when nothing is active. Distinct-until-changed. */
    fun state(): Flow<LivePillState?> =
        // Three inputs, one answer: a repository write lands at once, and the
        // seconds counting down cost nothing but a tick. The clocks are read
        // inside the combine, so the value is always resolved *now*.
        combine(timers.timers(), stopwatch.run(), ticker.ticks(ShellDefaults.PillTick)) { rows, run, _ ->
            LivePillSelector.select(rows, run, elapsed.elapsedRealtime(), wall.now())
        }.distinctUntilChanged()
}
