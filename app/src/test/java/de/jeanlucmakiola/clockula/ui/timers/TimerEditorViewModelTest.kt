package de.jeanlucmakiola.clockula.ui.timers

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.testing.FakeRingtoneCatalog
import de.jeanlucmakiola.clockula.testing.FakeRingtonePreviewer
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.PreviewEvent
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.TimerEngineHarness
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import de.jeanlucmakiola.clockula.testing.timerEngineHarness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * §5.13 — 19 cases. The timer editor writes as the user goes, exactly as the
 * alarm editor does (M5 D22/D24), and it owns exactly one override: the
 * ringtone, through M5's picker (D27). Deleting goes through the engine, so a
 * *ringing* timer cannot be deleted into a stuck ring (D2).
 */
class TimerEditorViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val catalog = FakeRingtoneCatalog()
    private val previewer = FakeRingtonePreviewer()
    private val uptime: Duration = 1_000.seconds

    private fun TestScope.editor(harness: TimerEngineHarness, timerId: Long = 1L) =
        TimerEditorViewModel(
            savedStateHandle = SavedStateHandle(mapOf(TimerRoutes.ARG_TIMER_ID to timerId)),
            timers = harness.timers,
            engine = harness.engine,
            settings = harness.settings,
            ringtones = catalog,
            preview = previewer,
            appScope = this,
        )

    private fun TimerEditorViewModel.editing(): TimerEditorUiState.Editing =
        state.value as TimerEditorUiState.Editing

    /** §5.13 #1 */
    @Test
    fun `an id no timer has is already gone`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)

        val viewModel = editor(harness, timerId = 404L)
        advanceUntilIdle()

        assertThat(viewModel.state.value).isEqualTo(TimerEditorUiState.Gone)
    }

    /** §5.13 #2 */
    @Test
    fun `rapid typing stores the last keystroke, in order`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = timerEngineHarness(tempDir)
            harness.given(idleTimer(id = 1L, label = ""))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onLabelTyped("P")
            viewModel.onLabelTyped("Pa")
            viewModel.onLabelTyped("Pas")
            viewModel.onLabelTyped("Pasta")
            advanceUntilIdle()

            assertThat(harness.timerDao.stored.single().label).isEqualTo("Pasta")
        }

    /** §5.13 #3 */
    @Test
    fun `leaving the editor does not lose the last keystroke`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = timerEngineHarness(tempDir)
            harness.given(idleTimer(id = 1L, label = ""))
            val viewModel = editor(harness)

            viewModel.onLabelTyped("Pasta")
            viewModel.onCleared()
            advanceUntilIdle()

            assertThat(harness.timerDao.stored.single().label).isEqualTo("Pasta")
        }

    /** §5.13 #4 */
    @Test
    fun `only an idle timer's length may be edited`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val rows = listOf(
            idleTimer(id = 1L),
            runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0),
            pausedTimer(id = 1L, remaining = 2.minutes),
            expiredTimer(id = 1L),
        )

        val answers = rows.map { row ->
            val harness = timerEngineHarness(tempDir.resolve(row.state.name).also { it.toFile().mkdirs() })
            harness.given(row)
            val viewModel = editor(harness)
            advanceUntilIdle()
            viewModel.editing().mode to viewModel.editing().canEditDuration
        }

        assertThat(answers).containsExactly(
            TimerMode.IDLE to true,
            TimerMode.RUNNING to false,
            TimerMode.PAUSED to false,
            TimerMode.EXPIRED to false,
        ).inOrder()
    }

    /** §5.13 #5 */
    @Test
    fun `committing a duration on an idle timer moves its remaining with it`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)
        harness.given(idleTimer(id = 1L, duration = 5.minutes))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onDurationCommitted(90.seconds)
        advanceUntilIdle()

        val stored = harness.stored(1L)!!
        assertThat(stored.duration to stored.remaining).isEqualTo(90.seconds to 90.seconds)
    }

    /** §5.13 #6 */
    @Test
    fun `committing a duration on a running timer changes nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir)
            harness.given(runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0))
            val viewModel = editor(harness)
            advanceUntilIdle()
            val before = harness.timerDao.stored

            viewModel.onDurationCommitted(90.seconds)
            advanceUntilIdle()

            assertThat(harness.timerDao.stored).isEqualTo(before)
        }

    /** §5.13 #7 */
    @Test
    fun `a timer with no sound of its own inherits the app default`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir)
            harness.settings.setTimerRingtoneUri("content://media/2")
            harness.given(idleTimer(id = 1L, ringtoneUri = null))
            val viewModel = editor(harness)
            advanceUntilIdle()

            val ringtone = viewModel.editing().ringtone
            assertThat(ringtone.inherited to ringtone.effectiveUri)
                .isEqualTo(true to "content://media/2")
        }

    /** §5.13 #8 */
    @Test
    fun `a sound, then the app default, then silence all store what they say`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)
        harness.given(idleTimer(id = 1L))
        val viewModel = editor(harness)
        advanceUntilIdle()

        val stored = listOf("content://media/1", null, Ringtones.SILENT_URI).map { choice ->
            viewModel.onRingtoneChosen(choice)
            advanceUntilIdle()
            harness.stored(1L)!!.ringtoneUri
        }

        assertThat(stored).containsExactly("content://media/1", null, Ringtones.SILENT_URI).inOrder()
    }

    /** §5.13 #9 */
    @Test
    fun `an unreadable sound is reported, never rewritten`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir)
            catalog.unplayable = setOf("content://media/1")
            harness.given(idleTimer(id = 1L, ringtoneUri = "content://media/1"))
            val viewModel = editor(harness)
            advanceUntilIdle()

            assertThat(
                viewModel.editing().ringtone.unavailable to harness.stored(1L)!!.ringtoneUri,
            ).isEqualTo(true to "content://media/1")
        }

    /** §5.13 #10 */
    @Test
    fun `typing waits on no provider round-trip`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)
        harness.given(idleTimer(id = 1L, label = "P", ringtoneUri = "content://media/1"))
        val viewModel = editor(harness)
        advanceUntilIdle()
        check(viewModel.editing().ringtone.title == "Argon")
        val queriesAfterLoad = catalog.metadataCalls

        repeat(12) { viewModel.onLabelTyped("P".repeat(it + 1)) }
        advanceUntilIdle()

        assertThat(catalog.metadataCalls).isEqualTo(queriesAfterLoad)
    }

    /** §5.13 #11 */
    @Test
    fun `opening the picker loads the device's tones once`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir)
            harness.given(idleTimer(id = 1L))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onOpenRingtonePicker()
            advanceUntilIdle()

            assertThat(catalog.alarmTonesCalls).isEqualTo(1)
        }

    /** §5.13 #12 */
    @Test
    fun `closing the picker stops the preview`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)
        harness.given(idleTimer(id = 1L))
        val viewModel = editor(harness)
        advanceUntilIdle()
        viewModel.onPreview("content://media/1")
        advanceUntilIdle()

        viewModel.onCloseRingtonePicker()
        advanceUntilIdle()

        assertThat(previewer.events.last()).isEqualTo(PreviewEvent.Stopped)
    }

    /** §5.13 #13 */
    @Test
    fun `leaving the editor stops the preview`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)
        harness.given(idleTimer(id = 1L))
        val viewModel = editor(harness)
        advanceUntilIdle()
        viewModel.onPreview("content://media/1")
        advanceUntilIdle()

        viewModel.onCleared()
        advanceUntilIdle()

        assertThat(previewer.events.last()).isEqualTo(PreviewEvent.Stopped)
    }

    /** §5.13 #14 */
    @Test
    fun `a second preview stops the first before it plays`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir)
            harness.given(idleTimer(id = 1L))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onPreview("content://media/1")
            advanceUntilIdle()
            viewModel.onPreview("content://media/2")
            advanceUntilIdle()

            assertThat(previewer.events).containsExactly(
                PreviewEvent.Played("content://media/1"),
                PreviewEvent.Stopped,
                PreviewEvent.Played("content://media/2"),
            ).inOrder()
        }

    /** §5.13 #15 */
    @Test
    fun `previewing nothing or silence only stops`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)
        harness.given(idleTimer(id = 1L))
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onPreview(null)
        viewModel.onPreview(Ringtones.SILENT_URI)
        advanceUntilIdle()

        assertThat(previewer.events.filterIsInstance<PreviewEvent.Played>()).isEmpty()
        assertThat(previewer.events).isNotEmpty()
    }

    /** §5.13 #16 */
    @Test
    fun `deleting takes the timer, the state and the ring session with it`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = timerEngineHarness(tempDir)
        harness.given(expiredTimer(id = 1L))
        harness.ringState.set(T0 - 30.seconds)
        val viewModel = editor(harness)
        advanceUntilIdle()

        viewModel.onDelete()
        advanceUntilIdle()

        assertThat(harness.timerDao.stored).isEmpty()
        assertThat(viewModel.state.value to harness.ringState.current())
            .isEqualTo(TimerEditorUiState.Gone to null)
    }

    /** §5.13 #17 */
    @Test
    fun `deleting a running timer cancels its expiry slot`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir)
            harness.given(runningTimerWith(id = 1L, left = 4.minutes, elapsedNow = uptime, wallNow = T0))
            harness.engine.resync()
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onDelete()
            advanceUntilIdle()

            assertThat(harness.scheduler.expiryAt).isNull()
        }

    /** §5.13 #18 */
    @Test
    fun `a grant that cannot be made persistent is disclosed, not refused`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = timerEngineHarness(tempDir)
            catalog.canPersist = false
            harness.given(idleTimer(id = 1L))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onDocumentPicked("content://docs/a")
            advanceUntilIdle()

            assertThat(
                harness.stored(1L)!!.ringtoneUri to viewModel.editing().ringtone.accessMayLapse,
            ).isEqualTo("content://docs/a" to true)
        }

    /** §5.13 #19 */
    @Test
    fun `a keystroke racing the expiry write loses neither`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = timerEngineHarness(tempDir)
            harness.given(runningTimerWith(id = 1L, left = 1.seconds, elapsedNow = uptime - 1.minutes))
            val viewModel = editor(harness)
            advanceUntilIdle()

            viewModel.onLabelTyped("Pasta")
            harness.engine.onExpiryDue()
            advanceUntilIdle()

            val stored = harness.stored(1L)!!
            assertThat(stored.label to stored.state).isEqualTo("Pasta" to TimerState.EXPIRED)
        }
}
