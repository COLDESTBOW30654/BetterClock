package de.jeanlucmakiola.clockula.data.time

import de.jeanlucmakiola.clockula.domain.time.Ticker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/** The [Ticker] seam over `delay`: emit, then wait [ticks]' period, forever. */
@Singleton
class RealTicker @Inject constructor() : Ticker {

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
}
