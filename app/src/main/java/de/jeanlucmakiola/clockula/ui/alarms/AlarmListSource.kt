package de.jeanlucmakiola.clockula.ui.alarms

import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The engine, the ticker and the wall clock, combined into the list's rows. */
@Singleton
internal class AlarmListSource @Inject constructor(
    private val engine: AlarmEngine,
    private val wall: WallClock,
    private val ticker: Ticker,
) {
    /**
     * Distinct-until-changed. The cadence is the engine's `refresh` parameter,
     * not a countdown of our own: the screen takes the engine's resolution and
     * re-derives none of its time arithmetic (M5 D8).
     */
    fun rows(): Flow<List<AlarmRowState>> = engine
        .upcoming(ticker.ticks(AlarmsDefaults.NextFireTick))
        .map { upcoming -> AlarmListRows.from(upcoming, wall.now()) }
        .distinctUntilChanged()
}
