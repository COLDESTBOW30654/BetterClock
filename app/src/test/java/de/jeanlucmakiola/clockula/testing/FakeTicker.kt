package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.domain.time.ClockChanges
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
    private val units = mutableListOf<Duration>()

    /** Every period asked for, in order, so a test can pin the cadence. */
    val requestedPeriods: List<Duration> get() = periods.toList()

    /** Every aligned unit asked for, in order, so a test can pin that cadence too. */
    val requestedUnits: List<Duration> get() = units.toList()

    override fun ticks(period: Duration): Flow<Unit> {
        periods += period
        return stream()
    }

    /** Driven by [tick] like [ticks]: the alignment is `RealTicker`'s, tested there. */
    override fun alignedTicks(unit: Duration): Flow<Unit> {
        units += unit
        return stream()
    }

    private fun stream(): Flow<Unit> {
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

/** [ClockChanges] a test fires by hand, standing in for the system's broadcasts. */
class FakeClockChanges : ClockChanges {

    private val stream = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    override fun changes(): Flow<Unit> = stream

    /** One `TIME_SET`/`TIMEZONE_CHANGED`/`SCREEN_ON` to every collector. */
    suspend fun fire() {
        stream.emit(Unit)
    }
}
