package de.jeanlucmakiola.clockula.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.timers.QuickTileStateStore
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.tile.QuickTimerTileModel
import de.jeanlucmakiola.clockula.testing.TimerEngineHarness
import de.jeanlucmakiola.clockula.testing.timerEngineHarness
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration.Companion.minutes

/**
 * The quick-timer tile's tap (#26) over the **real** [TimerEngine] and a real
 * DataStore: what it starts, what it resets, and that the engine — so the
 * slot and the service — is what does both.
 */
class QuickTileTimerTest {

    private fun TimerEngineHarness.quickTile(): Pair<QuickTileTimer, QuickTileStateStore> {
        val state = QuickTileStateStore(store)
        return QuickTileTimer(timers, engine, settings, state, elapsed, wallClock) to state
    }

    @Test
    fun `a tap at rest starts a transient timer at the tile's duration`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val (tile, state) = harness.quickTile()
        harness.settings.setQuickTileDuration(3.minutes)

        tile.onTap()

        val started = harness.timers.timers().first().single()
        assertThat(started.duration).isEqualTo(3.minutes)
        assertThat(started.deleteAfterUse).isTrue()
        assertThat(started.state).isEqualTo(TimerState.RUNNING)
        assertThat(state.currentTimerId()).isEqualTo(started.id)
        assertThat(harness.service.active).isTrue()
        assertThat(tile.model.first()).isInstanceOf(QuickTimerTileModel.Running::class.java)
    }

    @Test
    fun `a second tap resets its timer, which deletes it, and the tile is at rest`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val (tile, state) = harness.quickTile()

        tile.onTap()
        tile.onTap()

        assertThat(harness.timers.timers().first()).isEmpty()
        assertThat(state.currentTimerId()).isNull()
        assertThat(harness.scheduler.expiryAt).isNull()
        assertThat(harness.service.active).isFalse()
        assertThat(tile.model.first()).isEqualTo(QuickTimerTileModel.AtRest(5.minutes))
    }

    @Test
    fun `a timer deleted elsewhere leaves the tile at rest, and the next tap starts afresh`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val (tile, state) = harness.quickTile()
        tile.onTap()
        val first = state.currentTimerId()!!

        harness.engine.delete(first)
        tile.onTap()

        val second = harness.timers.timers().first().single()
        assertThat(second.id).isNotEqualTo(first)
        assertThat(second.state).isEqualTo(TimerState.RUNNING)
    }

    @Test
    fun `a transient timer it created but never started is cleared by the next tap`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val (tile, state) = harness.quickTile()
        val stranded = harness.timers.create(TimerDraft(duration = 5.minutes, deleteAfterUse = true))
        state.setTimerId(stranded)

        tile.onTap()

        val left = harness.timers.timers().first().single()
        assertThat(left.id).isNotEqualTo(stranded)
        assertThat(left.state).isEqualTo(TimerState.RUNNING)
    }

    @Test
    fun `two taps at once start one timer and reset it, never two`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val (tile, _) = harness.quickTile()

        launch { tile.onTap() }
        launch { tile.onTap() }
        testScheduler.advanceUntilIdle()

        assertThat(harness.timers.timers().first()).isEmpty()
    }

    @Test
    fun `it never touches a timer it did not start`(@TempDir tempDir: Path) = runTest {
        val harness = timerEngineHarness(tempDir)
        val (tile, _) = harness.quickTile()
        val other = harness.timers.create(TimerDraft(duration = 10.minutes))
        harness.engine.start(other)

        tile.onTap()
        tile.onTap()

        assertThat(harness.timers.timers().first().map { it.id to it.state }).containsExactly(other to TimerState.RUNNING)
    }
}
