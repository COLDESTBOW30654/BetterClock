package de.jeanlucmakiola.clockula.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.Registration
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.alarmEngineHarness
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate

/** A scheduled date and a pause, end to end through the real engine (#21). */
class AlarmEngineScheduleTest {

    private val june18 = LocalDate.of(2026, 6, 18)

    @Test
    fun `a scheduled alarm is registered for its date`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.alarmDao.insert(AlarmMapper.toEntity(alarmAt(hour = 7).copy(scheduledDate = june18)))

        harness.engine.reschedule()

        assertThat(harness.scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-18T07:00+02:00"), 1L))
    }

    @Test
    fun `a scheduled alarm rings on its date, then switches off and lets the date go`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.alarmDao.insert(AlarmMapper.toEntity(alarmAt(hour = 7).copy(scheduledDate = june18)))
            harness.engine.reschedule()
            val fireAt = offsetInstant("2026-06-18T07:00+02:00")

            harness.givenRinging(alarmId = 1L, at = fireAt)
            harness.engine.dismiss(1L)

            assertThat(harness.alarms.find(1L)!!.enabled).isFalse()
            assertThat(harness.scheduler.next).isNull()

            // Two days on, any reschedule clears the spent date from the row.
            harness.wallClock.instant = instantAt(BERLIN, "2026-06-20T09:00")
            harness.engine.reschedule()
            assertThat(harness.alarms.find(1L)!!.scheduledDate).isNull()
        }

    @Test
    fun `a paused alarm is registered for the first day after the pause`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        val pause = PauseRange(LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 12))
        harness.alarmDao.insert(
            AlarmMapper.toEntity(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY).copy(pause = pause)),
        )

        harness.engine.reschedule()

        assertThat(harness.scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-13T07:00+02:00"), 1L))
    }

    @Test
    fun `an ended pause clears itself and the alarm keeps ringing as before`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-20T05:00"))
        val pause = PauseRange(LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 12))
        harness.alarmDao.insert(
            AlarmMapper.toEntity(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY).copy(pause = pause)),
        )

        harness.engine.reschedule()

        assertThat(harness.alarms.find(1L)!!.pause).isNull()
        assertThat(harness.alarms.find(1L)!!.enabled).isTrue()
        assertThat(harness.scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-20T07:00+02:00"), 1L))
    }

    @Test
    fun `a pause still running is left alone by a reschedule`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir)
        val pause = PauseRange(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 12))
        harness.alarmDao.insert(
            AlarmMapper.toEntity(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY).copy(pause = pause)),
        )

        harness.engine.reschedule()

        assertThat(harness.alarms.find(1L)!!.pause).isEqualTo(pause)
    }

    @Test
    fun `the list reads the paused alarm's next fire without writing anything`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-20T05:00"))
        val pause = PauseRange(LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 12))
        harness.alarmDao.insert(
            AlarmMapper.toEntity(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY).copy(pause = pause)),
        )

        val upcoming = harness.engine.upcoming().first().single()

        assertThat(upcoming.nextFire).isEqualTo(offsetInstant("2026-06-20T07:00+02:00"))
        // A read never writes: the ended pause waits for the next reschedule.
        assertThat(harness.alarms.find(1L)!!.pause).isEqualTo(pause)
    }

    @Test
    fun `a spent pause stored with its ends reversed is cleared too`(@TempDir tempDir: Path) = runTest {
        val harness = alarmEngineHarness(tempDir, now = instantAt(BERLIN, "2026-06-20T05:00"))
        val entity = AlarmMapper.toEntity(alarmAt(hour = 7, repeatDays = RepeatDays.EVERY_DAY)).copy(
            pauseStart = LocalDate.of(2026, 6, 12).toEpochDay(),
            pauseEnd = LocalDate.of(2026, 6, 10).toEpochDay(),
        )
        harness.alarmDao.insert(entity)

        harness.engine.reschedule()

        assertThat(harness.alarmDao.stored.single().pauseStart).isNull()
    }

    @Test
    fun `a one-shot given a date while snoozed stays on when the snooze is dismissed`(@TempDir tempDir: Path) =
        runTest {
            val harness = alarmEngineHarness(tempDir)
            harness.givenAlarm(hour = 7)
            harness.engine.reschedule()
            harness.givenRinging(alarmId = 1L, at = offsetInstant("2026-06-10T07:00+02:00"))
            harness.engine.snooze(1L)
            harness.alarms.edit(1L) { it.copy(scheduledDate = june18) }

            harness.engine.dismiss(1L)

            assertThat(harness.alarms.find(1L)!!.enabled).isTrue()
            assertThat(harness.scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-18T07:00+02:00"), 1L))
        }

    @Test
    fun `moving the time of a snoozed dated alarm later that day does not make it ring twice`(
        @TempDir tempDir: Path,
    ) = runTest {
        val harness = alarmEngineHarness(tempDir)
        harness.alarmDao.insert(
            AlarmMapper.toEntity(alarmAt(hour = 7).copy(scheduledDate = LocalDate.of(2026, 6, 10))),
        )
        harness.engine.reschedule()
        harness.givenRinging(alarmId = 1L, at = offsetInstant("2026-06-10T07:00+02:00"))
        harness.engine.snooze(1L)
        harness.alarms.edit(1L) { it.copy(time = de.jeanlucmakiola.clockula.domain.TimeOfDay(9, 0)) }

        harness.engine.dismiss(1L)

        val alarm = harness.alarms.find(1L)!!
        assertThat(alarm.enabled).isFalse()
        assertThat(alarm.scheduledDate).isNull()
        assertThat(harness.scheduler.next).isNull()
    }
}
