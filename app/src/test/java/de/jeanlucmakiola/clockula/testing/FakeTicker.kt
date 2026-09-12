package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.domain.time.Ticker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.time.Duration

/**
 * A [Ticker] the test drives by hand. Like `RealTicker` it replays one emission
 * to a fresh collector, so a subscriber is never blank for a cadence.
 */
class FakeTicker : Ticker {

    private val streams = mutableListOf<MutableSharedFlow<Unit>>()
    private val periods = mutableListOf<Duration>()

    /** Every period asked for, in order, so a test can pin the cadence. */
    val requestedPeriods: List<Duration> get() = periods.toList()

    override fun ticks(period: Duration): Flow<Unit> {
        periods += period
        val stream = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 64)
        check(stream.tryEmit(Unit))
        streams += stream
        return stream
    }

    /** One tick to every live collector. */
    suspend fun tick() {
        streams.toList().forEach { it.emit(Unit) }
    }
}
