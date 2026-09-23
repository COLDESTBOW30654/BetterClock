package de.jeanlucmakiola.clockula.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import de.jeanlucmakiola.clockula.testing.timerEngineHarness
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * `ACTION_DISMISS_TIMER`'s two engine verbs. The stop-all the UI deliberately
 * does not offer is reachable here because an app that says "dismiss all
 * expired timers" has stated exactly which information it is discarding, which
 * a thumb on a ring has not (M9 D16, D17). Both narrow to EXPIRED: dismissing a
 * running countdown because a caller referenced it would destroy a measurement.
 */
class TimerEngineInteropTest {

    private val uptime: Duration = 1_000.seconds

    @Test
    fun `dismissing all expired timers resets exactly those`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L, sortOrder = 0))
        harness.given(expiredTimer(id = 2L, sortOrder = 1))
        harness.given(runningTimerWith(id = 3L, left = 4.minutes, elapsedNow = uptime, wallNow = T0, sortOrder = 2))

        val dismissed = harness.engine.dismissAllExpired()

        assertThat(dismissed).containsExactly(1L, 2L).inOrder()
        assertThat(listOf(harness.stored(1L)!!.state, harness.stored(2L)!!.state))
            .containsExactly(TimerState.IDLE, TimerState.IDLE)
    }

    @Test
    fun `a running timer is untouched by the stop-all`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L, sortOrder = 0))
        val running = harness.given(
            runningTimerWith(id = 2L, left = 4.minutes, elapsedNow = uptime, wallNow = T0, sortOrder = 1),
        )

        harness.engine.dismissAllExpired()

        assertThat(harness.stored(2L)).isEqualTo(running)
        assertThat(harness.scheduler.expiryAt).isEqualTo(uptime + 4.minutes)
    }

    @Test
    fun `nothing expired is nothing to dismiss`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val running = harness.given(runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0))

        val dismissed = harness.engine.dismissAllExpired()

        assertThat(dismissed).isEmpty()
        assertThat(harness.stored(1L)).isEqualTo(running)
    }

    @Test
    fun `the stop-all closes a sounding ring session and takes the service down`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L))
        harness.engine.serviceState(alreadyAlerted = false)

        harness.engine.dismissAllExpired()

        assertThat(harness.ringState.current()).isNull()
        assertThat(harness.service.active).isFalse()
    }

    @Test
    fun `dismissing one expired timer resets it`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L, duration = 5.minutes))

        val dismissed = harness.engine.dismissExpired(1L)

        assertThat(dismissed).isTrue()
        assertThat(harness.stored(1L)!!.state).isEqualTo(TimerState.IDLE)
    }

    @Test
    fun `dismissing a running timer is a silent no-op`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val running = harness.given(runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0))
        harness.engine.resync()

        val dismissed = harness.engine.dismissExpired(1L)

        assertThat(dismissed).isFalse()
        assertThat(harness.stored(1L)).isEqualTo(running)
        assertThat(harness.scheduler.expiryAt).isEqualTo(uptime + 4.minutes)
    }

    @Test
    fun `dismissing an id no timer has is false and throws nothing`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L))

        val dismissed = harness.engine.dismissExpired(404L)

        assertThat(dismissed).isFalse()
        assertThat(harness.stored(1L)!!.state).isEqualTo(TimerState.EXPIRED)
    }

    @Test
    fun `resetting a transient timer deletes it rather than returning it to idle`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L, deleteAfterUse = true))

        harness.engine.reset(1L)

        assertThat(harness.stored(1L)).isNull()
    }

    @Test
    fun `the stop-all deletes a transient timer too`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L, deleteAfterUse = true))

        harness.engine.dismissAllExpired()

        assertThat(harness.stored(1L)).isNull()
    }

    @Test
    fun `an ordinary expired timer stays in the list once it is reset`(@TempDir tempDir: Path) =
        runTest {
            val harness = timerEngineHarness(tempDir)
            harness.given(expiredTimer(id = 1L, duration = 5.minutes))

            harness.engine.reset(1L)

            assertThat(harness.stored(1L)?.state).isEqualTo(TimerState.IDLE)
        }

    @Test
    fun `deleting a transient timer hands the slot to the survivor`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        harness.given(
            runningTimerWith(
                id = 1L,
                left = 2.minutes,
                elapsedNow = uptime,
                wallNow = T0,
                sortOrder = 0,
                deleteAfterUse = true,
            ),
        )
        harness.given(runningTimerWith(id = 2L, left = 9.minutes, elapsedNow = uptime, wallNow = T0, sortOrder = 1))
        harness.engine.resync()

        harness.engine.reset(1L)

        assertThat(harness.stored(1L)).isNull()
        assertThat(harness.scheduler.expiryAt).isEqualTo(uptime + 9.minutes)
        assertThat(harness.service.active).isTrue()
    }
}
