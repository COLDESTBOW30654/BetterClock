package de.jeanlucmakiola.clockula.data.time

import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallBoundaries
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/** The [Ticker] seam over `delay`: emit, then wait [ticks]' period, forever. */
@Singleton
class RealTicker @Inject constructor(private val wallClock: WallClock) : Ticker {

    /**
     * Cold, and per-collector: two readouts on different cadences get two
     * independent streams, and a collector that walks away takes its own
     * `delay` with it. The first emission is immediate, so a subscriber is
     * never blank for a period.
     */
    override fun ticks(period: Duration): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(period)
        }
    }

    /**
     * Cold and per-collector, as [ticks] is. The wait is re-measured against
     * the wall clock after every emission rather than added up, so a `delay`
     * that ran a little long does not accumulate. A wall clock set mid-wait is
     * only caught up after that wait ends; a caller that cannot wait that long
     * restarts the flow on `ClockChanges`, as the world clock does.
     */
    override fun alignedTicks(unit: Duration): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(WallBoundaries.untilNext(wallClock.now(), unit))
        }
    }
}
