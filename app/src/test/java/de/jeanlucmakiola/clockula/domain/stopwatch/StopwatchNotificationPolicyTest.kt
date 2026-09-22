package de.jeanlucmakiola.clockula.domain.stopwatch

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.testing.T0
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * §5.4 — 12 cases. What the shade must show, decided as pure data (D4). The
 * chronometer base is `now - elapsed`, **derived at post time and never
 * stored**, which is how the notification gets a wall-clock base without
 * breaking the record's "no wall-clock field whatsoever" rule.
 */
class StopwatchNotificationPolicyTest {

    private val now: Duration = 1_000.seconds
    private val wall: Instant = T0

    private fun running(accumulated: Duration = Duration.ZERO, anchor: Duration? = now) = StopwatchRun(
        state = StopwatchState.RUNNING,
        accumulated = accumulated,
        startedAtElapsedRealtime = anchor,
    )

    private fun paused(accumulated: Duration = 90.seconds) = StopwatchRun(
        state = StopwatchState.PAUSED,
        accumulated = accumulated,
        startedAtElapsedRealtime = null,
    )

    private fun stateFor(
        run: StopwatchRun,
        lapCount: Int = 0,
        elapsedRealtime: Duration = now,
        wallClock: Instant = wall,
    ): StopwatchNotificationState? =
        StopwatchNotificationPolicy.stateFor(run, lapCount, elapsedRealtime, wallClock)

    /** §5.4 #1 */
    @Test
    fun `an idle stopwatch gives the service nothing to show`() {
        assertThat(stateFor(StopwatchRun())).isNull()
    }

    /** §5.4 #2 */
    @Test
    fun `a running stopwatch offers Lap and Pause`() {
        val state = stateFor(running(accumulated = 40.seconds))

        assertThat(state?.running to state?.actions).isEqualTo(
            true to listOf(StopwatchNotificationAction.LAP, StopwatchNotificationAction.PAUSE),
        )
    }

    /** §5.4 #3 */
    @Test
    fun `the chronometer base is the wall clock minus the elapsed reading`() {
        val state = stateFor(running(accumulated = 40.seconds))

        assertThat(state?.chronometerBase).isEqualTo(wall - 40.seconds)
    }

    /** §5.4 #4 */
    @Test
    fun `a paused stopwatch offers Resume and Reset and has nothing to tick`() {
        val state = stateFor(paused())

        assertThat(Triple(state?.running, state?.chronometerBase, state?.actions)).isEqualTo(
            Triple(
                false,
                null,
                listOf(StopwatchNotificationAction.RESUME, StopwatchNotificationAction.RESET),
            ),
        )
    }

    /** §5.4 #5 */
    @Test
    fun `a paused stopwatch shows what it banked`() {
        val state = stateFor(paused(accumulated = 90.seconds), elapsedRealtime = now + 3.hours)

        assertThat(state?.elapsed).isEqualTo(90.seconds)
    }

    /** §5.4 #6 */
    @Test
    fun `a running record from a previous boot is shown paused`() {
        val stale = running(accumulated = 25.seconds, anchor = now + 500.seconds)

        val state = stateFor(stale)

        assertThat(Triple(state?.running, state?.chronometerBase, state?.actions)).isEqualTo(
            Triple(
                false,
                null,
                listOf(StopwatchNotificationAction.RESUME, StopwatchNotificationAction.RESET),
            ),
        )
    }

    /** §5.4 #7 */
    @Test
    fun `no laps is no lap count`() {
        val state = stateFor(running(), lapCount = 0)

        assertThat(state?.lapCount).isEqualTo(0)
    }

    /** §5.4 #8 */
    @Test
    fun `the lap count is carried through`() {
        val state = stateFor(running(), lapCount = 4)

        assertThat(state?.lapCount).isEqualTo(4)
    }

    /** §5.4 #9 */
    @Test
    fun `a negative lap count is a caller's bug and is clamped`() {
        val state = stateFor(running(), lapCount = -3)

        assertThat(state?.lapCount).isEqualTo(0)
    }

    /** §5.4 #10 */
    @Test
    fun `three hours of wall clock move the base and not the reading`() {
        val run = running(accumulated = 40.seconds)
        val later = wall + 3.hours

        val state = stateFor(run, wallClock = later)

        assertThat(state?.elapsed to state?.chronometerBase)
            .isEqualTo(40.seconds to later - 40.seconds)
    }

    /** §5.4 #11 */
    @Test
    fun `five seconds of monotonic clock move the reading and the base with it`() {
        val run = running(accumulated = 40.seconds)

        val state = stateFor(run, elapsedRealtime = now + 5.seconds)

        assertThat(state?.elapsed to state?.chronometerBase)
            .isEqualTo(45.seconds to wall - 45.seconds)
    }

    /** §5.4 #12 */
    @Test
    fun `a stopwatch at zero has its base at now`() {
        val state = stateFor(running(accumulated = Duration.ZERO))

        assertThat(state?.chronometerBase).isEqualTo(wall)
    }
}
