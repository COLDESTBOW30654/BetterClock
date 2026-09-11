package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The stopwatch is monotonic time and nothing else: it has no wall-clock
 * fallback, so a run that spans a reboot discards the segment it cannot know.
 */
class StopwatchSnapshotTest {

    private fun running(startedAtElapsedRealtime: Duration? = 1_000.seconds) = StopwatchRun(
        state = StopwatchState.RUNNING,
        accumulated = 42.seconds,
        startedAtElapsedRealtime = startedAtElapsedRealtime,
    )

    @Test
    fun `a fresh stopwatch reads zero`() {
        val run = StopwatchRun()

        val snapshot = run.snapshotAt(500.seconds)

        assertThat(snapshot).isEqualTo(
            StopwatchSnapshot(Duration.ZERO, isRunning = false, anchorIsStale = false),
        )
    }

    @Test
    fun `a paused stopwatch reads its accumulated time`() {
        val run = StopwatchRun(state = StopwatchState.PAUSED, accumulated = 42.seconds)

        val snapshot = run.snapshotAt(9_999.seconds)

        assertThat(snapshot).isEqualTo(
            StopwatchSnapshot(42.seconds, isRunning = false, anchorIsStale = false),
        )
    }

    @Test
    fun `a running stopwatch adds the current segment`() {
        val run = running()

        val snapshot = run.snapshotAt(1_010.seconds)

        assertThat(snapshot).isEqualTo(
            StopwatchSnapshot(52.seconds, isRunning = true, anchorIsStale = false),
        )
    }

    @Test
    fun `exactly at the segment start it runs at the accumulated value`() {
        val run = running()

        val snapshot = run.snapshotAt(1_000.seconds)

        assertThat(snapshot).isEqualTo(
            StopwatchSnapshot(42.seconds, isRunning = true, anchorIsStale = false),
        )
    }

    @Test
    fun `after a reboot the lost segment is discarded`() {
        val run = running()

        val snapshot = run.snapshotAt(5.seconds)

        assertThat(snapshot).isEqualTo(
            StopwatchSnapshot(42.seconds, isRunning = false, anchorIsStale = true),
        )
    }

    @Test
    fun `a running record with no start anchor degrades instead of throwing`() {
        val run = running(startedAtElapsedRealtime = null)

        val snapshot = run.snapshotAt(1_010.seconds)

        assertThat(snapshot).isEqualTo(
            StopwatchSnapshot(42.seconds, isRunning = false, anchorIsStale = true),
        )
    }
}
