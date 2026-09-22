package de.jeanlucmakiola.clockula.domain.stopwatch

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * §5.2 — 12 cases. The one reading the pill, the notification and the tab all
 * share (D6). Its load-bearing rule: **the mode comes from the snapshot, not
 * from the stored row** — a RUNNING record whose anchor did not survive a
 * reboot reads PAUSED at what it banked.
 */
class StopwatchReadingsTest {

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

    private fun paused(accumulated: Duration = 42.seconds) = StopwatchRun(
        state = StopwatchState.PAUSED,
        accumulated = accumulated,
        startedAtElapsedRealtime = null,
    )

    /** §5.2 #1 */
    @Test
    fun `an idle stopwatch reads idle at zero`() {
        val reading = StopwatchReadings.of(StopwatchRun(), now)

        assertThat(reading).isEqualTo(
            StopwatchReading(
                mode = StopwatchState.IDLE,
                elapsed = Duration.ZERO,
                currentLapSplit = Duration.ZERO,
                anchorIsStale = false,
            ),
        )
    }

    /** §5.2 #2 */
    @Test
    fun `an idle record carrying an accumulated value still reads zero`() {
        val corrupt = StopwatchRun(state = StopwatchState.IDLE, accumulated = 30.seconds)

        val reading = StopwatchReadings.of(corrupt, now)

        assertThat(reading.mode to reading.elapsed).isEqualTo(StopwatchState.IDLE to Duration.ZERO)
    }

    /** §5.2 #3 */
    @Test
    fun `a running stopwatch adds the segment since its anchor`() {
        val run = running(accumulated = 10.seconds, anchor = now - 30.seconds)

        val reading = StopwatchReadings.of(run, now)

        assertThat(reading.mode to reading.elapsed).isEqualTo(StopwatchState.RUNNING to 40.seconds)
    }

    /** §5.2 #4 */
    @Test
    fun `a running stopwatch read at its own anchor reads what it banked`() {
        val run = running(accumulated = 10.seconds, anchor = now)

        val reading = StopwatchReadings.of(run, now)

        assertThat(reading.mode to reading.elapsed).isEqualTo(StopwatchState.RUNNING to 10.seconds)
    }

    /** §5.2 #5 */
    @Test
    fun `a paused stopwatch does not move with the monotonic clock`() {
        val run = paused(accumulated = 42.seconds)

        val reading = StopwatchReadings.of(run, now + 9.seconds)

        assertThat(reading.mode to reading.elapsed).isEqualTo(StopwatchState.PAUSED to 42.seconds)
    }

    /** §5.2 #6 */
    @Test
    fun `a running record anchored in a previous boot reads paused and stale`() {
        val run = running(accumulated = 25.seconds, anchor = now + 500.seconds)

        val reading = StopwatchReadings.of(run, now)

        assertThat(Triple(reading.mode, reading.elapsed, reading.anchorIsStale))
            .isEqualTo(Triple(StopwatchState.PAUSED, 25.seconds, true))
    }

    /** §5.2 #7 */
    @Test
    fun `a running record with no anchor at all reads paused and stale`() {
        val run = running(accumulated = 25.seconds, anchor = null)

        val reading = StopwatchReadings.of(run, now)

        assertThat(Triple(reading.mode, reading.elapsed, reading.anchorIsStale))
            .isEqualTo(Triple(StopwatchState.PAUSED, 25.seconds, true))
    }

    /** §5.2 #8 */
    @Test
    fun `the in-progress split is the elapsed reading minus the last lap's total`() {
        val run = running(accumulated = 30.seconds, anchor = now, lastLapCumulative = 12.seconds)

        val reading = StopwatchReadings.of(run, now)

        assertThat(reading.currentLapSplit).isEqualTo(18.seconds)
    }

    /** §5.2 #9 */
    @Test
    fun `with no lap recorded the in-progress split is the whole elapsed reading`() {
        val run = running(accumulated = 30.seconds, anchor = now, lastLapCumulative = Duration.ZERO)

        val reading = StopwatchReadings.of(run, now)

        assertThat(reading.currentLapSplit).isEqualTo(30.seconds)
    }

    /** §5.2 #10 */
    @Test
    fun `a lap total above the elapsed reading floors the split at zero`() {
        val run = running(accumulated = 10.seconds, anchor = now, lastLapCumulative = 40.seconds)

        val reading = StopwatchReadings.of(run, now)

        assertThat(reading.currentLapSplit).isEqualTo(Duration.ZERO)
    }

    /** §5.2 #11 */
    @Test
    fun `active is anything but idle`() {
        val answers = listOf(StopwatchRun(), running(), paused()).map(StopwatchReadings::isActive)

        assertThat(answers).containsExactly(false, true, true).inOrder()
    }

    /** §5.2 #12 */
    @Test
    fun `five seconds of monotonic clock is five seconds of elapsed`() {
        val run = running(accumulated = 10.seconds, anchor = now)

        val before = StopwatchReadings.of(run, now)
        val after = StopwatchReadings.of(run, now + 5.seconds)

        assertThat(after).isEqualTo(
            before.copy(
                elapsed = before.elapsed + 5.seconds,
                currentLapSplit = before.currentLapSplit + 5.seconds,
            ),
        )
    }
}
