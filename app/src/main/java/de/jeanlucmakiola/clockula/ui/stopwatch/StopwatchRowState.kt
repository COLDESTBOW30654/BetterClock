package de.jeanlucmakiola.clockula.ui.stopwatch

import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.stopwatch.LapEmphasis
import de.jeanlucmakiola.clockula.domain.stopwatch.LapStats
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchLaps
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchReadings
import kotlin.time.Duration

enum class LapKind { RECORDED, IN_PROGRESS }

data class LapRowState(
    /** 1-based. The in-progress row's index is `recorded.size + 1`. */
    val index: Int,
    val kind: LapKind,
    /** Never negative (D11). */
    val split: Duration,
    val cumulative: Duration,
    /** Always NONE for [LapKind.IN_PROGRESS] (D7). */
    val emphasis: LapEmphasis,
)

sealed interface StopwatchUiState {
    /** Before the first repository emission. Not "idle". */
    data object Loading : StopwatchUiState

    data class Loaded(
        /** The reading's mode, not the stored state (D6). */
        val mode: StopwatchState,
        val elapsed: Duration,
        /** Newest first; empty when no lap has been recorded (D11). */
        val laps: List<LapRowState>,
        val canLap: Boolean,
    ) : StopwatchUiState
}

internal object StopwatchRows {
    /**
     * The recorded rows, newest first, with their best/worst emphasis. Pure, and
     * derived from the lap table **alone** — nothing here moves with the clock,
     * so the source computes it once per lap change rather than once per 60 Hz
     * tick (a 999-row sort and a thousand allocations sixty times a second, for
     * data that only changes when Lap is tapped).
     */
    fun recorded(laps: List<Lap>): List<LapRowState> {
        val stats = LapStats.of(laps)
        return laps.sortedByDescending { it.index }.map { lap ->
            LapRowState(
                index = lap.index,
                kind = LapKind.RECORDED,
                split = lap.split,
                cumulative = lap.cumulative,
                emphasis = stats.emphasisFor(lap.index),
            )
        }
    }

    /** Pure; never throws. */
    fun from(
        run: StopwatchRun,
        laps: List<Lap>,
        elapsedRealtime: Duration,
    ): StopwatchUiState.Loaded = fromRecorded(run, recorded(laps), elapsedRealtime)

    /**
     * As [from], over rows [recorded] has already derived. This is the per-tick
     * path: only the hero figure and the in-progress row can move. (A separate
     * name rather than an overload: both signatures erase to the same `List`.)
     */
    fun fromRecorded(
        run: StopwatchRun,
        recorded: List<LapRowState>,
        elapsedRealtime: Duration,
    ): StopwatchUiState.Loaded {
        val reading = StopwatchReadings.of(run, elapsedRealtime)
        if (reading.mode == StopwatchState.IDLE) {
            // An idle stopwatch shows no lap list, whatever the table still
            // holds: the next start clears it anyway.
            return StopwatchUiState.Loaded(
                mode = StopwatchState.IDLE,
                elapsed = Duration.ZERO,
                laps = emptyList(),
                canLap = false,
            )
        }

        // The in-progress row only exists once a lap has been recorded: with
        // none, its split *and* its total equal the hero figure, and the tab
        // would print the same number three times (D11).
        val laps = if (recorded.isEmpty()) {
            emptyList()
        } else {
            buildList(recorded.size + 1) {
                add(
                    LapRowState(
                        index = recorded.size + 1,
                        kind = LapKind.IN_PROGRESS,
                        split = reading.currentLapSplit,
                        cumulative = reading.elapsed,
                        emphasis = LapEmphasis.NONE,
                    ),
                )
                addAll(recorded)
            }
        }

        return StopwatchUiState.Loaded(
            mode = reading.mode,
            elapsed = reading.elapsed,
            laps = laps,
            canLap = reading.mode == StopwatchState.RUNNING && recorded.size < StopwatchLaps.MAX,
        )
    }
}
