package de.jeanlucmakiola.clockula.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.testing.RingEvent
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.ringState
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration.Companion.minutes

/**
 * The engine's delete and its Undo: the ring and the snooze notification go
 * with the row, and what comes back is re-registered and never rings stale.
 */
class AlarmEngineDeleteTest {

    private val sevenToday = offsetInstant("2026-06-10T07:00+02:00")
    private val sevenTomorrow = offsetInstant("2026-06-11T07:00+02:00")

    @Test
    fun `deleting an alarm that is not there returns nothing to undo`(@TempDir dir: Path) = runTest {
        val harness = alarmEngineHarness(dir)

        assertThat(harness.engine.delete(1L)).isNull()
    }

    @Test
    fun `deleting a snoozed alarm clears its notification and frees the slot`(@TempDir dir: Path) = runTest {
        val harness = alarmEngineHarness(dir)
        harness.givenAlarm(id = 1L, hour = 7)
        harness.givenRinging(alarmId = 1L, at = sevenToday)
        harness.engine.snooze(1L)

        harness.engine.delete(1L)

        assertThat(listOf(harness.notifier.cleared.last(), harness.scheduler.next, harness.stateDao.stored))
            .isEqualTo(listOf(1L, null, emptyList<Any>()))
    }

    @Test
    fun `undoing the delete of a snoozed alarm brings the snooze and its notification back`(@TempDir dir: Path) =
        runTest {
            val harness = alarmEngineHarness(dir)
            harness.givenAlarm(id = 1L, hour = 7)
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            harness.engine.snooze(1L)
            val until = sevenToday + 10.minutes
            val deleted = checkNotNull(harness.engine.delete(1L))
            harness.notifier.shown.clear()

            val restored = harness.engine.restore(deleted)

            assertThat(listOf(restored, harness.scheduler.next?.fireAt, harness.notifier.shown))
                .isEqualTo(listOf(true, until, listOf(1L to until)))
        }

    @Test
    fun `a snooze that lapsed while the alarm was gone comes back closed, with no notification`(@TempDir dir: Path) =
        runTest {
            val harness = alarmEngineHarness(dir)
            harness.givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            harness.givenRinging(alarmId = 1L, at = sevenToday)
            harness.engine.snooze(1L)
            val deleted = checkNotNull(harness.engine.delete(1L))
            harness.notifier.shown.clear()
            harness.wallClock.instant = sevenToday + 3.minutes * 60

            harness.engine.restore(deleted)

            assertThat(harness.notifier.shown to harness.scheduler.next?.fireAt)
                .isEqualTo(emptyList<Any>() to sevenTomorrow)
        }

    @Test
    fun `deleting the ringing alarm stops the ring and its backstop`(@TempDir dir: Path) = runTest {
        val harness = alarmEngineHarness(dir)
        harness.givenAlarm(id = 1L, hour = 7)
        harness.givenRinging(alarmId = 1L, at = sevenToday)

        harness.engine.delete(1L)

        assertThat(listOf(harness.ring.events.last(), harness.ring.ringing.value, harness.scheduler.autoSilence))
            .isEqualTo(listOf(RingEvent.Stopped(1L), null, null))
    }

    @Test
    fun `the list's delete leaves a ringing alarm ringing`(@TempDir dir: Path) = runTest {
        val harness = alarmEngineHarness(dir)
        harness.givenAlarm(id = 1L, hour = 7)
        harness.givenRinging(alarmId = 1L, at = sevenToday)

        val deleted = harness.engine.delete(1L, unlessRinging = true)

        assertThat(listOf(deleted, harness.ring.ringing.value, harness.alarms.find(1L)?.id))
            .isEqualTo(listOf(null, 1L, 1L))
    }

    @Test
    fun `a ringing one-shot comes back switched off and silent`(@TempDir dir: Path) = runTest {
        val harness = alarmEngineHarness(dir)
        harness.givenAlarm(id = 1L, hour = 7)
        harness.givenRinging(alarmId = 1L, at = sevenToday)
        val deleted = checkNotNull(harness.engine.delete(1L))

        harness.engine.restore(deleted)

        val alarm = checkNotNull(harness.alarms.find(1L))
        assertThat(listOf(alarm.enabled, harness.ring.ringing.value, harness.scheduler.next))
            .isEqualTo(listOf(false, null, null))
    }

    @Test
    fun `a ringing transient alarm leaves nothing to undo`(@TempDir dir: Path) = runTest {
        val harness = alarmEngineHarness(dir)
        harness.givenAlarm(id = 1L, hour = 7, deleteAfterUse = true)
        harness.givenRinging(alarmId = 1L, at = sevenToday)

        assertThat(harness.engine.delete(1L) to harness.alarmDao.stored).isEqualTo(null to emptyList<Any>())
    }

    @Test
    fun `undo writes nothing when the id has been taken in the meantime`(@TempDir dir: Path) = runTest {
        val harness = alarmEngineHarness(dir)
        harness.givenAlarm(id = 1L, hour = 7)
        val deleted = checkNotNull(harness.engine.delete(1L))
        val imported = alarmAt(id = 1L, hour = 9, label = "From a backup")
        harness.alarmDao.insert(AlarmMapper.toEntity(imported))
        harness.states.save(ringState(alarmId = 1L, handledOccurrence = sevenToday))

        val restored = harness.engine.restore(deleted)

        assertThat(listOf(restored, harness.alarms.find(1L), harness.states.state(1L).handledOccurrence))
            .isEqualTo(listOf(false, imported, sevenToday))
    }
}
