package de.jeanlucmakiola.clockula.ui.alarms

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.testing.AlarmEngineHarness
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeElapsedRealtimeClock
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.RingEvent
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The list over the **real** alarm engine: what the rows say, that the readout
 * advances on a tick without a repository write, and that switching off a
 * *ringing* alarm silences it first (M5 D11) instead of leaving it sounding
 * until the wake lock expires.
 */
class AlarmsViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val sevenToday = offsetInstant("2026-06-10T07:00+02:00")

    /**
     * The list's state is shared `WhileSubscribed`, so that the 30-second ticker
     * upstream is not left waking with nobody looking. A collector on the
     * background scope stands in for the screen's own
     * `collectAsStateWithLifecycle`; without one there is no subscriber and
     * nothing upstream would run.
     */
    private fun TestScope.viewModel(
        harness: AlarmEngineHarness,
        announcer: AlarmSetAnnouncer = AlarmSetAnnouncer(harness.engine, harness.wallClock, FakeElapsedRealtimeClock(), this),
        undo: AlarmUndo = AlarmUndo(FakeElapsedRealtimeClock()),
    ) = AlarmsViewModel(
        alarms = harness.alarms,
        engine = harness.engine,
        wall = harness.wallClock,
        zones = harness.zones,
        source = AlarmListSource(harness.engine, harness.wallClock, harness.ticker, harness.zones),
        announcer = announcer,
        undo = undo,
        appScope = this,
    ).also { viewModel -> backgroundScope.launch { viewModel.state.collect {} } }

    private fun AlarmsUiState.rows(): List<AlarmRowState> = (this as AlarmsUiState.Loaded).rows

    @Test
    fun `the list starts out loading and settles on what was stored`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)

            val viewModel = viewModel(harness)
            val before = viewModel.state.value
            advanceUntilIdle()

            assertThat(before to viewModel.state.value.rows().size)
                .isEqualTo(AlarmsUiState.Loading to 1)
        }

    @Test
    fun `an empty store settles on a real empty state, not on loading`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)

            val viewModel = viewModel(harness)
            advanceUntilIdle()

            assertThat(viewModel.state.value).isEqualTo(AlarmsUiState.Loaded(emptyList()))
        }

    @Test
    fun `adding an alarm stores an enabled one-shot at the next whole hour`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T06:12"))
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.openEditor.test {
                viewModel.onAddAlarm()
                val newId = awaitItem()
                advanceUntilIdle()

                val stored = harness.alarmDao.stored.single()
                assertThat(
                    listOf(
                        stored.id,
                        newId,
                        stored.enabled,
                        stored.repeatDays,
                        stored.label,
                        TimeOfDay(stored.hour, stored.minute),
                        listOf(
                            stored.ringtoneUri,
                            stored.vibrate,
                            stored.snoozeMinutes,
                            stored.snoozeLimit,
                            stored.volumeRampSeconds,
                            stored.dismissChallenge,
                        ),
                    ),
                ).containsExactly(
                    newId,
                    newId,
                    true,
                    RepeatDays.NONE.mask,
                    "",
                    TimeOfDay(7, 0),
                    listOf(null, null, null, null, null, null),
                ).inOrder()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a double-tapped plus creates one alarm and opens one editor`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T06:12"))
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.openEditor.test {
                viewModel.onAddAlarm()
                viewModel.onAddAlarm()
                advanceUntilIdle()

                // Two ids would leave the stack `alarms -> editor(A) -> editor(B)`,
                // with the user on the second alarm and the first behind back.
                val opened = awaitItem()
                expectNoEvents()
                assertThat(harness.alarmDao.stored.map { it.id }).containsExactly(opened)
            }
        }

    @Test
    fun `a new alarm is registered with the system at once`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T06:12"))
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onAddAlarm()
            advanceUntilIdle()

            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sevenToday)
        }

    @Test
    fun `switching an alarm off stores it disabled and clears the slot`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.engine.reschedule()
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onToggleEnabled(1L, enabled = false)
            advanceUntilIdle()

            assertThat(harness.alarmDao.stored.single().enabled to harness.scheduler.next)
                .isEqualTo(false to null)
        }

    @Test
    fun `switching an alarm on registers its next fire again`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, enabled = false)
            harness.engine.reschedule()
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onToggleEnabled(1L, enabled = true)
            advanceUntilIdle()

            assertThat(harness.scheduler.next?.fireAt).isEqualTo(sevenToday)
        }

    @Test
    fun `switching an alarm on says how long until it rings`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, minute = 12, enabled = false)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onToggleEnabled(1L, enabled = true)
            advanceUntilIdle()

            assertThat(viewModel.alarmSetNotice.first()?.countdown).isEqualTo(NextFireLabel.InHoursMinutes(2, 12))
        }

    @Test
    fun `switching the announced alarm back off takes the announcement back`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, enabled = false)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            // Both taps before either has run: the "on" read must not land last.
            viewModel.onToggleEnabled(1L, enabled = true)
            viewModel.onToggleEnabled(1L, enabled = false)
            advanceUntilIdle()

            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    @Test
    fun `switching off another alarm leaves the announcement standing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, enabled = false)
            harness.givenAlarm(id = 2L, hour = 9)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onToggleEnabled(1L, enabled = true)
            advanceUntilIdle()
            viewModel.onToggleEnabled(2L, enabled = false)
            advanceUntilIdle()

            assertThat(viewModel.alarmSetNotice.first()?.alarmId).isEqualTo(1L)
        }

    @Test
    fun `dismissing the announced alarm takes the announcement back`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY, enabled = false)
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            viewModel.onToggleEnabled(1L, enabled = true)
            advanceUntilIdle()

            viewModel.onDismissUpcoming(1L)
            advanceUntilIdle()

            // Skipped, still on — and still not re-announced: the dismissal is
            // the AlarmClock contract's, which the chip stays out of.
            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    @Test
    fun `switching another alarm off keeps one still settling`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.givenAlarm(id = 2L, hour = 9)
            val announcer = AlarmSetAnnouncer(harness.engine, harness.wallClock, FakeElapsedRealtimeClock(), this)
            val viewModel = viewModel(harness, announcer)
            advanceUntilIdle()

            // The editor's repeat days on alarm 1, still settling...
            announcer.announce(1L, settle = 1.seconds)
            // ...when alarm 2 is switched off in the list.
            viewModel.onToggleEnabled(2L, enabled = false)
            advanceUntilIdle()

            assertThat(viewModel.alarmSetNotice.first()?.alarmId).isEqualTo(1L)
        }

    @Test
    fun `an announcement that fell silent does not speak up when something else re-enables the alarm`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7, enabled = false)
        val viewModel = viewModel(harness)
        advanceUntilIdle()
        viewModel.onToggleEnabled(1L, enabled = true)
        viewModel.onToggleEnabled(1L, enabled = false)
        advanceUntilIdle()
        check(viewModel.alarmSetNotice.first() == null)

        // An AlarmClock intent switching it back on: intents never announce.
        harness.alarms.setEnabled(1L, enabled = true)

        assertThat(viewModel.alarmSetNotice.first()).isNull()
    }

    @Test
    fun `adding an alarm leaves the announcement to the editor`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onAddAlarm()
            advanceUntilIdle()

            assertThat(viewModel.alarmSetNotice.first()).isNull()
        }

    @Test
    fun `switching off the ringing alarm silences it first`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onToggleEnabled(1L, enabled = false)
            advanceUntilIdle()

            assertThat(
                listOf(
                    harness.ring.events.last(),
                    harness.ring.ringing.value,
                    harness.scheduler.autoSilence,
                    harness.alarmDao.stored.single().enabled,
                ),
            ).containsExactly(RingEvent.Stopped(1L), null, null, false).inOrder()
        }

    @Test
    fun `switching off another alarm leaves the ringing one ringing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.givenAlarm(id = 2L, hour = 9)
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            val ringEvents = harness.ring.events.toList()

            viewModel.onToggleEnabled(2L, enabled = false)
            advanceUntilIdle()

            assertThat(
                listOf(
                    harness.ring.events,
                    harness.states.state(1L).ringingSince != null,
                    harness.scheduler.autoSilence != null,
                ),
            ).containsExactly(ringEvents, true, true).inOrder()
        }

    @Test
    fun `switching off a snoozed alarm drops the snooze without stopping a ring`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            harness.engine.snooze(1L)
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            val ringEvents = harness.ring.events.toList()

            viewModel.onToggleEnabled(1L, enabled = false)
            advanceUntilIdle()

            assertThat(harness.states.state(1L).snoozedUntil to harness.ring.events)
                .isEqualTo(null to ringEvents)
        }

    @Test
    fun `the countdown advances on a tick, with no repository write at all`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T06:00"))
            harness.givenAlarm(id = 1L, hour = 7)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.state.test {
                assertThat(awaitItem().rows().single().nextFire)
                    .isEqualTo(NextFireLabel.InHoursMinutes(1, 0))

                harness.wallClock.advance(10.minutes)
                harness.ticker.tick()

                assertThat(awaitItem().rows().single().nextFire)
                    .isEqualTo(NextFireLabel.InMinutes(50))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a tick that changes nothing does not re-emit`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T06:00"))
            harness.givenAlarm(id = 1L, hour = 7)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.state.test {
                awaitItem()

                harness.ticker.tick()
                advanceUntilIdle()

                expectNoEvents()
            }
        }

    @Test
    fun `a skipped occurrence counts down to the one after it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T05:00"))
            harness.givenAlarm(
                id = 1L,
                hour = 7,
                repeatDays = RepeatDays.EVERY_DAY,
                skipNextOccurrence = true,
            )
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            assertThat(viewModel.state.value.rows().single().nextFire)
                .isEqualTo(NextFireLabel.InDaysHours(1, 2))
        }

    @Test
    fun `reading the list, ticks included, writes no ring state`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-10T06:00"))
            harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            val writesBefore = harness.stateDao.writes

            viewModel.state.test {
                awaitItem()
                repeat(3) {
                    harness.wallClock.advance(10.minutes)
                    harness.ticker.tick()
                    advanceUntilIdle()
                }
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(harness.stateDao.writes).isEqualTo(writesBefore)
        }

    @Test
    fun `an alarm deleted underneath the list disappears from it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.givenAlarm(id = 2L, hour = 9)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            harness.alarms.delete(1L)
            advanceUntilIdle()

            assertThat(viewModel.state.value.rows().map { it.id }).containsExactly(2L)
        }

    // --- swipe to delete, and the Undo ---

    @Test
    fun `a swiped alarm is deleted at once and offered back`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.givenAlarm(id = 2L, hour = 9)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onDelete(1L)
            advanceUntilIdle()

            assertThat(viewModel.state.value.rows().map { it.id } to viewModel.pendingUndo.value?.alarm?.id)
                .isEqualTo(listOf(2L) to 1L)
        }

    @Test
    fun `undo restores the alarm with its id and settings and re-registers it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, label = "Gym", repeatDays = RepeatDays.WEEKDAYS, skipNextOccurrence = true)
            harness.engine.reschedule()
            val before = harness.alarmDao.stored
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            viewModel.onDelete(1L)
            advanceUntilIdle()
            check(harness.scheduler.next == null)

            viewModel.onUndoDelete(checkNotNull(viewModel.pendingUndo.value))
            advanceUntilIdle()

            assertThat(Triple(harness.alarmDao.stored, harness.scheduler.next?.alarmId, viewModel.pendingUndo.value))
                .isEqualTo(Triple(before, 1L, null))
        }

    @Test
    fun `a second tap on undo restores once`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7)
        val viewModel = viewModel(harness)
        advanceUntilIdle()
        viewModel.onDelete(1L)
        advanceUntilIdle()
        val deleted = checkNotNull(viewModel.pendingUndo.value)

        viewModel.onUndoDelete(deleted)
        advanceUntilIdle()
        harness.alarms.delete(1L)
        viewModel.onUndoDelete(deleted)
        advanceUntilIdle()

        assertThat(harness.alarmDao.stored).isEmpty()
    }

    @Test
    fun `a timed-out Undo chip lets the delete stand`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = alarmEngineHarness(tempDir)
        harness.givenAlarm(id = 1L, hour = 7)
        val viewModel = viewModel(harness)
        advanceUntilIdle()
        viewModel.onDelete(1L)
        advanceUntilIdle()
        val deleted = checkNotNull(viewModel.pendingUndo.value)

        viewModel.onUndoExpired(deleted)
        viewModel.onUndoDelete(deleted)
        advanceUntilIdle()

        assertThat(harness.alarmDao.stored to viewModel.pendingUndo.value).isEqualTo(emptyList<Any>() to null)
    }

    @Test
    fun `a ringing alarm cannot be swiped away round its ring screen`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onDelete(1L)
            advanceUntilIdle()

            assertThat(listOf(harness.ring.ringing.value, harness.alarms.find(1L)?.id, viewModel.pendingUndo.value))
                .isEqualTo(listOf(1L, 1L, null))
        }

    // --- M9: the AlarmClock contract's dismissal, and the chooser dialog's ---

    @Test
    fun `dismissing a ringing alarm from the dialog closes the cycle`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.engine.reschedule()
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onDismissUpcoming(1L)
            advanceUntilIdle()

            assertThat(harness.states.state(1L).ringingSince).isNull()
            assertThat(harness.ring.events.last()).isEqualTo(RingEvent.Stopped(1L))
        }

    @Test
    fun `dismissing a repeating alarm only skips its next occurrence`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            harness.engine.reschedule()
            val viewModel = viewModel(harness)
            advanceUntilIdle()

            viewModel.onDismissUpcoming(1L)
            advanceUntilIdle()

            val alarm = harness.alarms.find(1L)!!
            assertThat(alarm.skipNextOccurrence to alarm.enabled).isEqualTo(true to true)
        }

    @Test
    fun `dismissing an id no alarm has writes nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.engine.reschedule()
            val viewModel = viewModel(harness)
            advanceUntilIdle()
            val before = harness.alarmDao.stored

            viewModel.onDismissUpcoming(404L)
            advanceUntilIdle()

            assertThat(harness.alarmDao.stored).isEqualTo(before)
        }
}
