package de.jeanlucmakiola.clockula.ui.stopwatch

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.stopwatch.LapEmphasis
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchLaps
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * §5.7 — 16 cases. The tab as pure data: the hero reading, the lap list newest
 * first, and the in-progress row that only exists once a lap has been recorded
 * (D10, D11).
 */
class StopwatchRowsTest {

    private val now: Duration = 1_000.seconds

    private fun running(
        accumulated: Duration = Duration.ZERO,
        anchor: Duration? = now,
        lastLapCumulative: Duration = Duration.ZERO,
    ) = StopwatchRun(
        state = StopwatchState.RUNNING,
        accumulated = accumulated,
        startedAtElapsedRealtime = anchor,
        lastLapCumulative = lastLapCumulative,
    )

    private fun paused(
        accumulated: Duration = 30.seconds,
        lastLapCumulative: Duration = Duration.ZERO,
    ) = StopwatchRun(
        state = StopwatchState.PAUSED,
        accumulated = accumulated,
        startedAtElapsedRealtime = null,
        lastLapCumulative = lastLapCumulative,
    )

    private fun lapsOf(vararg splits: Long): List<Lap> {
        var running = Duration.ZERO
        return splits.map { it.seconds }.mapIndexed { position, split ->
            running += split
            Lap(index = position + 1, split = split, cumulative = running)
        }
    }

    private fun rows(
        run: StopwatchRun,
        laps: List<Lap> = emptyList(),
        elapsedRealtime: Duration = now,
    ) = StopwatchRows.from(run, laps, elapsedRealtime)

    /** §5.7 #1 */
    @Test
    fun `an idle stopwatch is a zero readout with no list and no lap button`() {
        val state = rows(StopwatchRun())

        assertThat(state).isEqualTo(
            StopwatchUiState.Loaded(
                mode = StopwatchState.IDLE,
                elapsed = Duration.ZERO,
                laps = emptyList(),
                canLap = false,
            ),
        )
    }

    /** §5.7 #2 */
    @Test
    fun `a running stopwatch with no recorded lap shows no lap list at all`() {
        val state = rows(running(accumulated = 30.seconds))

        assertThat(state.laps).isEmpty()
    }

    /** §5.7 #3 */
    @Test
    fun `the first row is the lap in progress`() {
        val state = rows(
            running(accumulated = 30.seconds, lastLapCumulative = 12.seconds),
            lapsOf(12),
        )

        assertThat(state.laps.first().index to state.laps.first().kind)
            .isEqualTo(2 to LapKind.IN_PROGRESS)
    }

    /** §5.7 #4 */
    @Test
    fun `the lap list runs newest first`() {
        val state = rows(
            running(accumulated = 40.seconds, lastLapCumulative = 30.seconds),
            lapsOf(10, 10, 10),
        )

        assertThat(state.laps.map { it.index }).containsExactly(4, 3, 2, 1).inOrder()
    }

    /** §5.7 #5 */
    @Test
    fun `a paused stopwatch keeps its in-progress row, frozen`() {
        val state = rows(
            paused(accumulated = 30.seconds, lastLapCumulative = 20.seconds),
            lapsOf(10, 10),
            elapsedRealtime = now + 5.seconds,
        )

        assertThat(state.laps.first()).isEqualTo(
            LapRowState(
                index = 3,
                kind = LapKind.IN_PROGRESS,
                split = 10.seconds,
                cumulative = 30.seconds,
                emphasis = LapEmphasis.NONE,
            ),
        )
    }

    /** §5.7 #6 */
    @Test
    fun `the in-progress row splits from the last lap's total`() {
        val state = rows(
            running(accumulated = 30.seconds, lastLapCumulative = 12.seconds),
            lapsOf(12),
        )

        assertThat(state.laps.first().cumulative to state.laps.first().split)
            .isEqualTo(30.seconds to 18.seconds)
    }

    /** §5.7 #7 */
    @Test
    fun `a lap total above the reading floors the in-progress split at zero`() {
        val state = rows(
            running(accumulated = 10.seconds, lastLapCumulative = 40.seconds),
            lapsOf(40),
        )

        assertThat(state.laps.first().split).isEqualTo(Duration.ZERO)
    }

    /** §5.7 #8 */
    @Test
    fun `three recorded laps mark one best and one worst, and never the one in progress`() {
        val state = rows(
            running(accumulated = 30.seconds, lastLapCumulative = 21.seconds),
            lapsOf(10, 4, 7),
        )

        val byKind = state.laps.groupBy { it.kind }
        assertThat(byKind.getValue(LapKind.RECORDED).map { it.emphasis })
            .containsExactly(LapEmphasis.NONE, LapEmphasis.BEST, LapEmphasis.WORST)
        assertThat(byKind.getValue(LapKind.IN_PROGRESS).map { it.emphasis })
            .containsExactly(LapEmphasis.NONE)
    }

    /** §5.7 #9 */
    @Test
    fun `two recorded laps emphasise nothing`() {
        val state = rows(
            running(accumulated = 30.seconds, lastLapCumulative = 14.seconds),
            lapsOf(10, 4),
        )

        assertThat(state.laps.map { it.emphasis }.toSet()).containsExactly(LapEmphasis.NONE)
    }

    /** §5.7 #10 */
    @Test
    fun `a running stopwatch below the cap can still lap`() {
        val state = rows(running(accumulated = 30.seconds, lastLapCumulative = 10.seconds), lapsOf(10))

        assertThat(state.canLap).isTrue()
    }

    /** §5.7 #11 */
    @Test
    fun `a running stopwatch at the cap cannot lap again`() {
        val laps = (1..StopwatchLaps.MAX).map {
            Lap(index = it, split = 1.seconds, cumulative = it.seconds)
        }

        val state = rows(
            running(accumulated = 2_000.seconds, lastLapCumulative = StopwatchLaps.MAX.seconds),
            laps,
        )

        assertThat(state.canLap).isFalse()
    }

    /** §5.7 #12 */
    @Test
    fun `a paused stopwatch has nothing to lap`() {
        val state = rows(paused(lastLapCumulative = 10.seconds), lapsOf(10))

        assertThat(state.canLap).isFalse()
    }

    /** §5.7 #13 */
    @Test
    fun `a run anchored in a previous boot is presented as paused at what it banked`() {
        val stale = running(accumulated = 25.seconds, anchor = now + 500.seconds, lastLapCumulative = 10.seconds)

        val state = rows(stale, lapsOf(10))

        assertThat(Triple(state.mode, state.elapsed, state.canLap))
            .isEqualTo(Triple(StopwatchState.PAUSED, 25.seconds, false))
    }

    /** §5.7 #14 */
    @Test
    fun `laps handed over in any order come back in descending index order`() {
        val laps = lapsOf(10, 4, 7).shuffled()

        val state = rows(running(accumulated = 30.seconds, lastLapCumulative = 21.seconds), laps)

        val indices = state.laps.map { it.index }
        assertThat(indices).isEqualTo(indices.sortedDescending())
        assertThat(indices).containsExactly(4, 3, 2, 1)
    }

    /** §5.7 #15 */
    @Test
    fun `an idle stopwatch shows no lap list even when the table still holds one`() {
        val state = rows(StopwatchRun(), lapsOf(10, 4, 7))

        assertThat(state.laps).isEmpty()
    }

    /** §5.7 #16 */
    @Test
    fun `a second of monotonic clock moves only the reading and the lap in progress`() {
        val run = running(accumulated = 30.seconds, lastLapCumulative = 21.seconds)
        val laps = lapsOf(10, 4, 7)
        val before = rows(run, laps)

        val after = rows(run, laps, elapsedRealtime = now + 1.seconds)

        assertThat(after.elapsed).isEqualTo(before.elapsed + 1.seconds)
        assertThat(after.laps.filter { it.kind == LapKind.RECORDED })
            .isEqualTo(before.laps.filter { it.kind == LapKind.RECORDED })
    }

    // --- M7 review finding 4: the per-tick path must equal the whole-model one ---

    /**
     * `StopwatchSource` derives the recorded rows once per lap change and re-uses
     * them on every 60 Hz tick, so [StopwatchRows.fromRecorded] has to produce
     * exactly what [StopwatchRows.from] does — including the idle case, where the
     * rows are dropped whatever the table holds.
     */
    @Test
    fun `the per-tick path produces the same state as the whole model`() {
        val laps = lapsOf(10, 4, 7)
        val runs = listOf(
            StopwatchRun(),
            running(accumulated = 30.seconds, lastLapCumulative = 21.seconds),
            paused(accumulated = 30.seconds, lastLapCumulative = 21.seconds),
            running(accumulated = 30.seconds, anchor = now + 500.seconds, lastLapCumulative = 21.seconds),
        )

        runs.forEach { run ->
            assertThat(StopwatchRows.fromRecorded(run, StopwatchRows.recorded(laps), now))
                .isEqualTo(StopwatchRows.from(run, laps, now))
        }
    }
}
