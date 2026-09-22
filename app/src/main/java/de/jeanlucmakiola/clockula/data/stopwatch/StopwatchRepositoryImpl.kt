package de.jeanlucmakiola.clockula.data.stopwatch

import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchReadings
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The run record lives in DataStore and the laps in Room, so a run survives
 * process death without a table of one row. Everything here is monotonic — the
 * wall clock is never consulted.
 */
@Singleton
class StopwatchRepositoryImpl @Inject constructor(
    private val lapDao: LapDao,
    private val stateStore: StopwatchStateStore,
    private val elapsedRealtimeClock: ElapsedRealtimeClock,
) : StopwatchRepository {

    override fun run(): Flow<StopwatchRun> = stateStore.run

    override fun laps(): Flow<List<Lap>> = lapDao.observeAll().map(LapMapper::toDomain)

    override suspend fun currentRun(): StopwatchRun = stateStore.current()

    override suspend fun lapCount(): Int = lapDao.count()

    override suspend fun start() {
        val run = stateStore.current()
        val now = elapsedRealtimeClock.elapsedRealtime()
        when (run.state) {
            StopwatchState.RUNNING -> return
            StopwatchState.PAUSED ->
                stateStore.set(
                    run.copy(
                        state = StopwatchState.RUNNING,
                        // Resuming banks the floor a readout already applies: a lap
                        // recorded inside a segment the reboot repair discarded is a
                        // real measurement, so the run is at least that far along
                        // (D11). Without this the record ticks from below its own
                        // last lap, and the shade's free-running chronometer — posted
                        // from the floored reading — would count while the tab sat
                        // frozen.
                        accumulated = maxOf(run.accumulated, run.lastLapCumulative),
                        startedAtElapsedRealtime = now,
                    ),
                )
            StopwatchState.IDLE -> {
                // A fresh run, not a resume: last run's laps would be nonsense here.
                lapDao.deleteAll()
                stateStore.set(
                    StopwatchRun(
                        state = StopwatchState.RUNNING,
                        accumulated = Duration.ZERO,
                        startedAtElapsedRealtime = now,
                        lastLapCumulative = Duration.ZERO,
                    ),
                )
            }
        }
    }

    override suspend fun pause() {
        val run = stateStore.current()
        if (run.state != StopwatchState.RUNNING) return

        // The value every surface is showing, not the raw snapshot: banking less
        // than the user was just reading would make the readout jump backwards.
        val elapsed = StopwatchReadings.of(run, elapsedRealtimeClock.elapsedRealtime()).elapsed
        stateStore.set(
            run.copy(
                state = StopwatchState.PAUSED,
                accumulated = elapsed,
                startedAtElapsedRealtime = null,
            ),
        )
    }

    override suspend fun reset() {
        lapDao.deleteAll()
        stateStore.set(StopwatchRun())
    }

    override suspend fun lap(): Lap? {
        val run = stateStore.current()
        if (run.state != StopwatchState.RUNNING) return null

        // The same floored reading the hero figure, the lap table and the shade
        // are all showing: a lap that recorded a cumulative *below* the previous
        // lap's would drag `lastLapCumulative` — and with it every readout —
        // backwards (D11).
        val cumulative = StopwatchReadings.of(run, elapsedRealtimeClock.elapsedRealtime()).elapsed
        val entity = lapDao.appendLap(cumulative.inWholeMilliseconds)
        stateStore.set(run.copy(lastLapCumulative = cumulative))
        return LapMapper.toDomain(entity)
    }

    /**
     * The segment since [StopwatchRun.startedAtElapsedRealtime] ran on a clock the
     * reboot reset, so it cannot be measured — and the stopwatch has no wall-clock
     * fallback by design. Banking what was already accumulated loses the segment
     * honestly; carrying the anchor over would invent one.
     */
    override suspend fun pauseAfterReboot() {
        val run = stateStore.current()
        if (run.state != StopwatchState.RUNNING) return

        stateStore.set(run.copy(state = StopwatchState.PAUSED, startedAtElapsedRealtime = null))
    }
}
