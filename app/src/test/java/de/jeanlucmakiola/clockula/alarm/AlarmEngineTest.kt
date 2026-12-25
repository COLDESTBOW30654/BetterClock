package de.jeanlucmakiola.clockula.alarm

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.alarms.AlarmMapper
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepositoryImpl
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepository
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepositoryImpl
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import de.jeanlucmakiola.clockula.domain.alarm.FireOutcome
import de.jeanlucmakiola.clockula.domain.alarm.FireSource
import de.jeanlucmakiola.clockula.domain.alarm.ScheduleMode
import de.jeanlucmakiola.clockula.domain.alarm.SnoozeOutcome
import de.jeanlucmakiola.clockula.domain.resolveSettings
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.FakeAlarmDao
import de.jeanlucmakiola.clockula.testing.FakeAlarmNotifier
import de.jeanlucmakiola.clockula.testing.FakeAlarmScheduler
import de.jeanlucmakiola.clockula.testing.FakeAlarmStateDao
import de.jeanlucmakiola.clockula.testing.FakeRingCoordinator
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import de.jeanlucmakiola.clockula.testing.FakeZoneProvider
import de.jeanlucmakiola.clockula.testing.NEW_YORK
import de.jeanlucmakiola.clockula.testing.RecordingRebootRepair
import de.jeanlucmakiola.clockula.testing.Registration
import de.jeanlucmakiola.clockula.testing.RingEvent
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.ringState
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The engine over the real repositories, fake DAOs and the four injected Android
 * seams — the whole milestone end to end, with nothing left to race.
 */
class AlarmEngineTest {

    private val alarmDao = FakeAlarmDao()
    private val stateDao = FakeAlarmStateDao(alarms = alarmDao)
    private val wallClock = FakeWallClock(instantAt(BERLIN, "2026-06-10T05:00"))
    private val zones = FakeZoneProvider(BERLIN)
    private val scheduler = FakeAlarmScheduler()
    private val ring = FakeRingCoordinator()
    private val notifier = FakeAlarmNotifier()
    private val rebootRepair = RecordingRebootRepair()

    private val alarms = AlarmRepositoryImpl(alarmDao, wallClock)
    private val states = AlarmStateRepositoryImpl(stateDao)

    private val sevenToday = offsetInstant("2026-06-10T07:00+02:00")
    private val sevenTomorrow = offsetInstant("2026-06-11T07:00+02:00")

    private fun TestScope.settings(tempDir: Path): SettingsPrefs = SettingsPrefs(
        PrefStore(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
                produceFile = { tempDir.resolve("clockula_prefs_test.preferences_pb").toFile() },
            ),
        ),
    )

    private fun engineOver(settings: SettingsPrefs) = AlarmEngine(
        alarms = alarms,
        states = states,
        settings = settings,
        scheduler = scheduler,
        ring = ring,
        notifier = notifier,
        rebootRepair = rebootRepair,
        wallClock = wallClock,
        zones = zones,
        holidays = de.jeanlucmakiola.clockula.testing.FakeHolidayRepository(),
    )

    private fun TestScope.engine(tempDir: Path) = engineOver(settings(tempDir))

    private suspend fun givenAlarm(
        id: Long = 1L,
        hour: Int = 7,
        minute: Int = 0,
        repeatDays: RepeatDays = RepeatDays.NONE,
        enabled: Boolean = true,
        skipNextOccurrence: Boolean = false,
        snoozeMinutes: Int? = null,
        snoozeLimit: Int? = null,
    ): Alarm {
        val alarm = alarmAt(
            id = id,
            hour = hour,
            minute = minute,
            repeatDays = repeatDays,
            enabled = enabled,
            skipNextOccurrence = skipNextOccurrence,
            snoozeMinutes = snoozeMinutes,
            snoozeLimit = snoozeLimit,
        )
        alarmDao.insert(AlarmMapper.toEntity(alarm))
        return alarm
    }

    private suspend fun givenRingingAt(alarmId: Long, occurrence: Instant, since: Instant) {
        states.save(ringState(alarmId = alarmId, ringingSince = since, handledOccurrence = occurrence))
    }

    // --- T86–T96: reschedule ---

    @Test
    fun `with no alarms the next-alarm slot is cancelled and nothing is written`(@TempDir dir: Path) = runTest {
        val engine = engine(dir)

        val scheduled = engine.reschedule()

        assertThat(scheduled).isNull()
        assertThat(scheduler.cancelNextCount).isEqualTo(1)
        assertThat(stateDao.writes).isEqualTo(0)
    }

    @Test
    fun `one enabled alarm is registered at its next occurrence`(@TempDir dir: Path) = runTest {
        givenAlarm()
        val engine = engine(dir)

        val scheduled = engine.reschedule()

        assertThat(scheduler.next).isEqualTo(Registration(sevenToday, 1L))
        assertThat(scheduled?.alarmId).isEqualTo(1L)
        assertThat(scheduled?.source).isEqualTo(FireSource.OCCURRENCE)
    }

    @Test
    fun `only the earliest of several alarms occupies the single slot`(@TempDir dir: Path) = runTest {
        givenAlarm(id = 1L, hour = 8)
        givenAlarm(id = 2L, hour = 6)
        givenAlarm(id = 3L, hour = 7)
        val engine = engine(dir)

        engine.reschedule()

        assertThat(scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-10T06:00+02:00"), 2L))
    }

    @Test
    fun `two alarms at the same instant are broken by the lower id`(@TempDir dir: Path) = runTest {
        givenAlarm(id = 2L, hour = 7)
        givenAlarm(id = 1L, hour = 7)
        val engine = engine(dir)

        engine.reschedule()

        assertThat(scheduler.next).isEqualTo(Registration(sevenToday, 1L))
    }

    @Test
    fun `only disabled alarms means nothing is registered`(@TempDir dir: Path) = runTest {
        givenAlarm(enabled = false)
        val engine = engine(dir)

        val scheduled = engine.reschedule()

        assertThat(scheduled).isNull()
        assertThat(scheduler.cancelNextCount).isEqualTo(1)
    }

    @Test
    fun `a disabled earlier alarm does not take the slot from an enabled later one`(@TempDir dir: Path) =
        runTest {
            givenAlarm(id = 1L, hour = 6, enabled = false)
            givenAlarm(id = 2L, hour = 8)
            val engine = engine(dir)

            engine.reschedule()

            assertThat(scheduler.next).isEqualTo(Registration(offsetInstant("2026-06-10T08:00+02:00"), 2L))
        }

    @Test
    fun `without exact alarms the alarm is still registered, and says so`(@TempDir dir: Path) = runTest {
        scheduler.mode = ScheduleMode.INEXACT_FALLBACK
        givenAlarm()
        val engine = engine(dir)

        val scheduled = engine.reschedule()

        assertThat(scheduler.next).isEqualTo(Registration(sevenToday, 1L))
        assertThat(scheduled?.mode).isEqualTo(ScheduleMode.INEXACT_FALLBACK)
    }

    @Test
    fun `rescheduling a skipping alarm persists the watermark and registers the one after`(
        @TempDir dir: Path,
    ) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true)
        val engine = engine(dir)

        engine.reschedule()

        assertThat(states.state(1L).skippedOccurrence).isEqualTo(sevenToday)
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `a consumed skip clears both the flag and the watermark`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true)
        states.save(ringState(skippedOccurrence = offsetInstant("2026-06-09T07:00+02:00")))
        val engine = engine(dir)

        engine.reschedule()

        assertThat(alarms.find(1L)?.skipNextOccurrence).isFalse()
        assertThat(states.state(1L).skippedOccurrence).isNull()
    }

    @Test
    fun `skipping a one-shot alarm disables it and empties the slot`(@TempDir dir: Path) = runTest {
        givenAlarm(skipNextOccurrence = true)
        val engine = engine(dir)

        engine.reschedule()

        assertThat(alarms.find(1L)?.enabled).isFalse()
        assertThat(scheduler.cancelNextCount).isEqualTo(1)
        assertThat(scheduler.next).isNull()
    }

    @Test
    fun `rescheduling twice with the clock unmoved writes nothing the second time`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true)
            val engine = engine(dir)
            engine.reschedule()
            val writesAfterArming = stateDao.writes

            engine.reschedule()

            assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
            assertThat(stateDao.writes).isEqualTo(writesAfterArming)
        }

    // --- T97–T106: onFire ---

    @Test
    fun `a live occurrence starts the ring, records it and arms the backstop`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)

        val outcome = engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(outcome).isEqualTo(FireOutcome.Ringing(1L))
        assertThat(ring.ringing.value).isEqualTo(1L)
        assertThat(states.state(1L).ringingSince).isEqualTo(sevenToday)
        assertThat(states.state(1L).handledOccurrence).isEqualTo(sevenToday)
        assertThat(scheduler.autoSilence)
            .isEqualTo(Registration(sevenToday + ClockDefaults().alarmSilenceAfter, 1L))
    }

    @Test
    fun `an alarm deleted between scheduling and firing is ignored, and the slot is re-resolved`(
        @TempDir dir: Path,
    ) = runTest {
        wallClock.instant = sevenToday
        val engine = engine(dir)

        val outcome = engine.onFire(alarmId = 404L, scheduledFor = sevenToday)

        assertThat(outcome).isEqualTo(FireOutcome.Ignored)
        assertThat(ring.events).isEmpty()
        assertThat(stateDao.stored).isEmpty()
        assertThat(scheduler.cancelNextCount).isEqualTo(1)
    }

    @Test
    fun `an alarm disabled between scheduling and firing does not ring`(@TempDir dir: Path) = runTest {
        givenAlarm(enabled = false)
        wallClock.instant = sevenToday
        val engine = engine(dir)

        val outcome = engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(outcome).isEqualTo(FireOutcome.Ignored)
        assertThat(ring.events).isEmpty()
    }

    @Test
    fun `a stale fire from half an hour ago is ignored`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday + 30.minutes
        val engine = engine(dir)

        val outcome = engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(outcome).isEqualTo(FireOutcome.Ignored)
        assertThat(ring.events).isEmpty()
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `a fire a minute late still rings`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday + 60.seconds
        val engine = engine(dir)

        val outcome = engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(outcome).isEqualTo(FireOutcome.Ringing(1L))
    }

    @Test
    fun `a newly firing alarm takes over from the one already ringing`(@TempDir dir: Path) = runTest {
        givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
        val eightToday = offsetInstant("2026-06-10T08:00+02:00")
        givenAlarm(id = 2L, hour = 8, repeatDays = RepeatDays.EVERY_DAY)
        givenRingingAt(alarmId = 1L, occurrence = sevenToday, since = sevenToday)
        wallClock.instant = eightToday
        val engine = engine(dir)

        engine.onFire(alarmId = 2L, scheduledFor = eightToday)

        assertThat(states.state(1L).ringingSince).isNull()
        assertThat(states.state(1L).handledOccurrence).isEqualTo(sevenToday)
        assertThat(ring.ringing.value).isEqualTo(2L)
        assertThat(ring.events).containsAtLeast(RingEvent.Stopped(1L), RingEvent.Started(2L)).inOrder()
    }

    @Test
    fun `a snooze fire clears the snooze without moving the handled occurrence`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            val snoozeAt = sevenToday + 10.minutes
            states.save(
                ringState(snoozedUntil = snoozeAt, snoozeCount = 1, handledOccurrence = sevenToday),
            )
            wallClock.instant = snoozeAt
            val engine = engine(dir)

            engine.onFire(alarmId = 1L, scheduledFor = snoozeAt)

            assertThat(states.state(1L).snoozedUntil).isNull()
            assertThat(states.state(1L).handledOccurrence).isEqualTo(sevenToday)
            assertThat(states.state(1L).snoozeCount).isEqualTo(1)
        }

    @Test
    fun `a snooze delivered late after a reboot still rings`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val snoozeAt = sevenToday + 9.minutes
        states.save(
            ringState(snoozedUntil = snoozeAt, snoozeCount = 1, handledOccurrence = sevenToday),
        )
        wallClock.instant = snoozeAt + 4.minutes
        val engine = engine(dir)

        val outcome = engine.onFire(alarmId = 1L, scheduledFor = snoozeAt)

        assertThat(outcome).isEqualTo(FireOutcome.Ringing(1L))
        assertThat(states.state(1L).snoozeCount).isEqualTo(1)
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `a snooze delivered after its ring window is ignored`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val snoozeAt = sevenToday + 9.minutes
        states.save(
            ringState(snoozedUntil = snoozeAt, snoozeCount = 1, handledOccurrence = sevenToday),
        )
        wallClock.instant = snoozeAt + 11.minutes
        val engine = engine(dir)

        val outcome = engine.onFire(alarmId = 1L, scheduledFor = snoozeAt)

        assertThat(outcome).isEqualTo(FireOutcome.Ignored)
        assertThat(ring.events).isEmpty()
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `the ringing alarm never takes the next-alarm slot from another one`(@TempDir dir: Path) = runTest {
        givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
        givenAlarm(id = 2L, hour = 8, repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)

        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(scheduler.next?.alarmId).isEqualTo(2L)
    }

    @Test
    fun `after firing, a repeating alarm's slot holds tomorrow rather than today`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday
            val engine = engine(dir)

            engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

            assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
        }

    @Test
    fun `firing clears any snoozed notification`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)

        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(notifier.cleared).contains(1L)
    }

    // --- T107–T114: snooze ---

    @Test
    fun `snoozing stops the ring and registers the snooze as the next alarm`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        val outcome = engine.snooze(1L)

        assertThat(outcome).isEqualTo(SnoozeOutcome.Snoozed(1L, sevenToday + 10.minutes, 2))
        assertThat(states.state(1L).ringingSince).isNull()
        assertThat(states.state(1L).snoozeCount).isEqualTo(1)
        assertThat(ring.events).contains(RingEvent.Stopped(1L))
        assertThat(scheduler.cancelAutoSilenceCount).isEqualTo(1)
        assertThat(notifier.shown).contains(1L to sevenToday + 10.minutes)
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenToday + 10.minutes)
    }

    @Test
    fun `a per-alarm snooze interval beats the default`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, snoozeMinutes = 7)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        val outcome = engine.snooze(1L)

        assertThat((outcome as SnoozeOutcome.Snoozed).until).isEqualTo(sevenToday + 7.minutes)
    }

    @Test
    fun `without an override the stored default interval is used`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val settings = settings(dir)
        settings.setSnoozeMinutes(20)
        wallClock.instant = sevenToday
        val engine = engineOver(settings)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        val outcome = engine.snooze(1L)

        assertThat((outcome as SnoozeOutcome.Snoozed).until).isEqualTo(sevenToday + 20.minutes)
    }

    @Test
    fun `snoozing twice counts twice and leaves one snooze of the default limit`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday
            val engine = engine(dir)
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
            engine.snooze(1L)
            wallClock.instant = sevenToday + 10.minutes
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday + 10.minutes)

            val outcome = engine.snooze(1L)

            assertThat(states.state(1L).snoozeCount).isEqualTo(2)
            assertThat((outcome as SnoozeOutcome.Snoozed).remainingSnoozes).isEqualTo(1)
        }

    @Test
    fun `a snooze past the limit dismisses rather than leaving the alarm ringing`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY, snoozeLimit = 1)
            wallClock.instant = sevenToday
            val engine = engine(dir)
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
            engine.snooze(1L)
            wallClock.instant = sevenToday + 10.minutes
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday + 10.minutes)

            val outcome = engine.snooze(1L)

            assertThat(outcome).isEqualTo(SnoozeOutcome.LimitReached(1L))
            assertThat(ring.ringing.value).isNull()
            assertThat(states.state(1L).snoozedUntil).isNull()
            assertThat(states.state(1L).ringingSince).isNull()
            assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
        }

    @Test
    fun `a refused snooze can keep the alarm ringing instead of dismissing it`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, snoozeLimit = 0)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        val outcome = engine.snooze(1L, dismissIfRefused = false)

        assertThat(outcome).isEqualTo(SnoozeOutcome.Refused(1L))
        assertThat(ring.ringing.value).isEqualTo(1L)
        assertThat(states.state(1L).ringingSince).isEqualTo(sevenToday)
    }

    @Test
    fun `a snooze limit of zero refuses the very first snooze`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, snoozeLimit = 0)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        val outcome = engine.snooze(1L)

        assertThat(outcome).isEqualTo(SnoozeOutcome.LimitReached(1L))
    }

    @Test
    fun `snoozing when nothing is ringing changes nothing`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val engine = engine(dir)
        val before = stateDao.stored

        val outcome = engine.snooze(1L)

        assertThat(outcome).isEqualTo(SnoozeOutcome.NotRinging)
        assertThat(stateDao.stored).isEqualTo(before)
    }

    @Test
    fun `snoozing an unknown alarm is a no-op rather than a crash`(@TempDir dir: Path) = runTest {
        val engine = engine(dir)

        val outcome = engine.snooze(404L)

        assertThat(outcome).isEqualTo(SnoozeOutcome.NotRinging)
        assertThat(stateDao.writes).isEqualTo(0)
    }

    // --- T115–T121: dismiss and auto-silence ---

    @Test
    fun `dismissing closes the cycle and keeps the dismissal watermark`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        engine.dismiss(1L)

        assertThat(ring.events).contains(RingEvent.Stopped(1L))
        assertThat(scheduler.cancelAutoSilenceCount).isEqualTo(1)
        assertThat(notifier.cleared).contains(1L)
        val state = states.state(1L)
        assertThat(state.ringingSince).isNull()
        assertThat(state.snoozedUntil).isNull()
        assertThat(state.snoozeCount).isEqualTo(0)
        assertThat(state.handledOccurrence).isEqualTo(sevenToday)
    }

    @Test
    fun `dismissing a repeating alarm leaves it enabled and armed for the next occurrence`(
        @TempDir dir: Path,
    ) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        engine.dismiss(1L)

        assertThat(alarms.find(1L)?.enabled).isTrue()
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `dismissing a one-shot alarm disables it and empties the slot`(@TempDir dir: Path) = runTest {
        givenAlarm()
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        engine.dismiss(1L)

        assertThat(alarms.find(1L)?.enabled).isFalse()
        assertThat(scheduler.next).isNull()
    }

    @Test
    fun `dismissing a snoozed alarm drops the snooze and re-arms the occurrence`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday
            val engine = engine(dir)
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
            engine.snooze(1L)

            engine.dismiss(1L)

            assertThat(states.state(1L).snoozedUntil).isNull()
            assertThat(notifier.cleared).contains(1L)
            assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
        }

    @Test
    fun `auto-silence closes the cycle as missed rather than as a snooze`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday + 10.minutes

        engine.onAutoSilence(1L)

        assertThat(ring.ringing.value).isNull()
        assertThat(states.state(1L).snoozeCount).isEqualTo(0)
        assertThat(states.state(1L).snoozedUntil).isNull()
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `auto-silence for an alarm that is no longer ringing does nothing`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val engine = engine(dir)
        val writesBefore = stateDao.writes

        engine.onAutoSilence(1L)

        assertThat(ring.events).isEmpty()
        assertThat(stateDao.writes).isEqualTo(writesBefore)
    }

    @Test
    fun `auto-silencing a one-shot alarm closes its cycle, so it is disabled`(@TempDir dir: Path) = runTest {
        givenAlarm()
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday + 10.minutes

        engine.onAutoSilence(1L)

        assertThat(alarms.find(1L)?.enabled).isFalse()
    }

    // --- T122–T131: boot, process death and system events ---

    @Test
    fun `boot repairs first and then registers the next alarm`(@TempDir dir: Path) = runTest {
        givenAlarm()
        val engine = engine(dir)

        engine.onBootCompleted()

        assertThat(rebootRepair.calls).isEqualTo(1)
        assertThat(scheduler.next).isEqualTo(Registration(sevenToday, 1L))
    }

    @Test
    fun `a ring interrupted by a reboot is resumed with its backstop re-armed`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday + 2.minutes
            givenRingingAt(alarmId = 1L, occurrence = sevenToday, since = sevenToday)
            val engine = engine(dir)

            engine.onBootCompleted()

            assertThat(ring.ringing.value).isEqualTo(1L)
            assertThat(scheduler.autoSilence)
                .isEqualTo(Registration(sevenToday + ClockDefaults().alarmSilenceAfter, 1L))
        }

    @Test
    fun `a ring the device slept through is not resumed, it is missed`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday + 40.minutes
        givenRingingAt(alarmId = 1L, occurrence = sevenToday, since = sevenToday)
        val engine = engine(dir)

        engine.onBootCompleted()

        // Closing the stale ring stops whatever might still sound; nothing starts.
        assertThat(ring.events).containsExactly(RingEvent.Stopped(1L))
        assertThat(states.state(1L).ringingSince).isNull()
        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `a ring survives process death because it is rebuilt from storage`(@TempDir dir: Path) = runTest {
        val alarm = givenAlarm(repeatDays = RepeatDays.EVERY_DAY, snoozeMinutes = 7)
        val settings = settings(dir)
        wallClock.instant = sevenToday
        engineOver(settings).onFire(alarmId = 1L, scheduledFor = sevenToday)

        val revived = engineOver(settings)

        assertThat(revived.resumeRingingIfAny()).isEqualTo(1L)
        val session = revived.ringSession()
        assertThat(session?.alarm).isEqualTo(alarm)
        assertThat(session?.settings).isEqualTo(alarm.resolveSettings(settings.currentDefaults()))
        assertThat(session?.startedAt).isEqualTo(sevenToday)
    }

    @Test
    fun `there is no ring session when nothing is ringing`(@TempDir dir: Path) = runTest {
        givenAlarm()
        val engine = engine(dir)

        assertThat(engine.ringSession()).isNull()
    }

    @Test
    fun `a ring session may only be snoozed while snoozes are left`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, snoozeLimit = 1)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        assertThat(engine.ringSession()?.canSnooze).isTrue()
        engine.snooze(1L)

        wallClock.instant = sevenToday + 10.minutes
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday + 10.minutes)

        assertThat(engine.ringSession()?.canSnooze).isFalse()
    }

    @Test
    fun `a zone change re-resolves the same local time into a different instant`(@TempDir dir: Path) =
        runTest {
            givenAlarm()
            val engine = engine(dir)
            engine.reschedule()

            zones.zone = NEW_YORK
            engine.onSystemTimeOrZoneChanged()

            assertThat(scheduler.next?.fireAt).isEqualTo(offsetInstant("2026-06-10T07:00-04:00"))
        }

    @Test
    fun `a clock nudged back inside the grace window does not re-ring a dismissed alarm`(
        @TempDir dir: Path,
    ) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday + 5.seconds
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        engine.dismiss(1L)

        wallClock.instant = sevenToday + 30.seconds
        engine.onSystemTimeOrZoneChanged()

        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `a clock nudged forward past an occurrence keeps it inside the grace window`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            val engine = engine(dir)

            wallClock.instant = sevenToday + 90.seconds
            engine.onSystemTimeOrZoneChanged()

            assertThat(scheduler.next?.fireAt).isEqualTo(sevenToday)
        }

    @Test
    fun `a clock jumped ten minutes past an occurrence misses it`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val engine = engine(dir)

        wallClock.instant = sevenToday + 10.minutes
        engine.onSystemTimeOrZoneChanged()

        assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
    }

    @Test
    fun `an app update re-registers the next alarm`(@TempDir dir: Path) = runTest {
        givenAlarm()
        val engine = engine(dir)

        engine.onPackageReplaced()

        assertThat(scheduler.next).isEqualTo(Registration(sevenToday, 1L))
    }

    // --- #17: the ring window is the "Silence after" setting ---

    @Test
    fun `the backstop is armed at the chosen silence-after, not ten minutes`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val settings = settings(dir)
        settings.setAlarmSilenceAfterMinutes(25)
        val engine = engineOver(settings)

        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(scheduler.autoSilence).isEqualTo(Registration(sevenToday + 25.minutes, 1L))
    }

    @Test
    fun `Never arms the backstop at the hard stop`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val settings = settings(dir)
        settings.setAlarmSilenceAfterMinutes(SilenceAfter.NEVER)
        val engine = engineOver(settings)

        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

        assertThat(scheduler.autoSilence).isEqualTo(Registration(sevenToday + SilenceAfter.HARD_STOP, 1L))
    }

    @Test
    fun `a reschedule inside a longer window keeps the ring going`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val settings = settings(dir)
        settings.setAlarmSilenceAfterMinutes(25)
        val engine = engineOver(settings)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday + 20.minutes

        engine.reschedule()

        assertThat(ring.ringing.value).isEqualTo(1L)
        assertThat(states.state(1L).ringingSince).isEqualTo(sevenToday)
        assertThat(scheduler.autoSilence).isEqualTo(Registration(sevenToday + 25.minutes, 1L))
    }

    @Test
    fun `shortening silence-after mid-ring stops a ring already past the new window`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday
            val settings = settings(dir)
            val engine = engineOver(settings)
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
            wallClock.instant = sevenToday + 5.minutes

            settings.setAlarmSilenceAfterMinutes(1)
            engine.reschedule()

            assertThat(ring.ringing.value).isNull()
            assertThat(ring.events.last()).isEqualTo(RingEvent.Stopped(1L))
            assertThat(states.state(1L).ringingSince).isNull()
            assertThat(scheduler.autoSilence).isNull()
            assertThat(scheduler.next?.fireAt).isEqualTo(sevenTomorrow)
        }

    @Test
    fun `a ring interrupted by a reboot resumes inside a longer window`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday + 20.minutes
        givenRingingAt(alarmId = 1L, occurrence = sevenToday, since = sevenToday)
        val settings = settings(dir)
        settings.setAlarmSilenceAfterMinutes(25)
        val engine = engineOver(settings)

        engine.onBootCompleted()

        assertThat(ring.ringing.value).isEqualTo(1L)
        assertThat(scheduler.autoSilence).isEqualTo(Registration(sevenToday + 25.minutes, 1L))
    }

    @Test
    fun `a late snooze is kept for as long as the chosen window`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val snoozeAt = sevenToday + 9.minutes
        states.save(
            ringState(snoozedUntil = snoozeAt, snoozeCount = 1, handledOccurrence = sevenToday),
        )
        wallClock.instant = snoozeAt + 20.minutes
        val settings = settings(dir)
        settings.setAlarmSilenceAfterMinutes(25)
        val engine = engineOver(settings)

        val outcome = engine.onFire(alarmId = 1L, scheduledFor = snoozeAt)

        assertThat(outcome).isEqualTo(FireOutcome.Ringing(1L))
    }

    @Test
    fun `upcoming measures a ring against the chosen window`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday + 20.minutes
        givenRingingAt(alarmId = 1L, occurrence = sevenToday, since = sevenToday)
        val settings = settings(dir)
        settings.setAlarmSilenceAfterMinutes(25)
        val engine = engineOver(settings)

        val entry = engine.upcoming().first().single()

        assertThat(entry.source).isEqualTo(FireSource.RESUMED_RING)
    }

    @Test
    fun `raising silence-after mid-ring moves the backstop at once`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val settings = settings(dir)
        val engine = engineOver(settings)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday + 3.minutes

        engine.setAlarmSilenceAfter(SilenceAfter.NEVER)

        assertThat(ring.ringing.value).isEqualTo(1L)
        assertThat(scheduler.autoSilence).isEqualTo(Registration(sevenToday + SilenceAfter.HARD_STOP, 1L))
    }

    @Test
    fun `lowering silence-after below a ring's age closes it as missed at once`(@TempDir dir: Path) = runTest {
        givenAlarm()
        wallClock.instant = sevenToday
        val settings = settings(dir)
        val engine = engineOver(settings)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday + 5.minutes

        engine.setAlarmSilenceAfter(1)

        assertThat(ring.ringing.value).isNull()
        assertThat(states.state(1L).ringingSince).isNull()
        assertThat(scheduler.autoSilence).isNull()
        // A one-shot alarm's cycle has closed, so it is off, not armed for tomorrow.
        assertThat(alarms.find(1L)?.enabled).isFalse()
    }

    @Test
    fun `changing silence-after with nothing ringing touches nothing`(@TempDir dir: Path) = runTest {
        givenAlarm()
        val settings = settings(dir)
        val engine = engineOver(settings)

        engine.setAlarmSilenceAfter(1)

        assertThat(ring.events).isEmpty()
        assertThat(scheduler.autoSilence).isNull()
    }

    @Test
    fun `a one-shot ring missed across a reboot is disabled, not re-armed for tomorrow`(@TempDir dir: Path) =
        runTest {
            givenAlarm()
            wallClock.instant = sevenToday + 40.minutes
            givenRingingAt(alarmId = 1L, occurrence = sevenToday, since = sevenToday)
            val engine = engine(dir)

            engine.onBootCompleted()

            assertThat(alarms.find(1L)?.enabled).isFalse()
            assertThat(scheduler.next).isNull()
        }

    @Test
    fun `a one-shot alarm displaced by another's fire is switched off`(@TempDir dir: Path) = runTest {
        givenAlarm(id = 1L, hour = 7)
        val sevenFive = offsetInstant("2026-06-10T07:05+02:00")
        givenAlarm(id = 2L, hour = 7, minute = 5, repeatDays = RepeatDays.EVERY_DAY)
        givenRingingAt(alarmId = 1L, occurrence = sevenToday, since = sevenToday)
        wallClock.instant = sevenFive
        val engine = engine(dir)

        engine.onFire(alarmId = 2L, scheduledFor = sevenFive)

        assertThat(alarms.find(1L)?.enabled).isFalse()
        assertThat(ring.ringing.value).isEqualTo(2L)
    }

    @Test
    fun `a stale ring left in storage cannot switch off the alarm that is firing`(@TempDir dir: Path) =
        runTest {
            givenAlarm()
            val yesterday = offsetInstant("2026-06-09T07:00+02:00")
            givenRingingAt(alarmId = 1L, occurrence = yesterday, since = yesterday)
            wallClock.instant = sevenToday
            val engine = engine(dir)

            val outcome = engine.onFire(alarmId = 1L, scheduledFor = sevenToday)

            assertThat(outcome).isEqualTo(FireOutcome.Ringing(1L))
            assertThat(alarms.find(1L)?.enabled).isTrue()
            assertThat(states.state(1L).ringingSince).isEqualTo(sevenToday)
        }

    @Test
    fun `a clock moved back mid-ring cannot stretch it past one window`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val settings = settings(dir)
        val engine = engineOver(settings)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday - 30.minutes

        engine.setAlarmSilenceAfter(5)

        assertThat(scheduler.autoSilence).isEqualTo(Registration(sevenToday - 30.minutes + 5.minutes, 1L))
    }

    @Test
    fun `a backstop reached with the clock still behind the ring's start closes it`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday
            val engine = engine(dir)
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
            wallClock.instant = sevenToday - 20.minutes

            engine.onAutoSilence(1L)

            assertThat(ring.ringing.value).isNull()
            assertThat(states.state(1L).ringingSince).isNull()
        }

    @Test
    fun `a clock moved back mid-ring re-arms the backstop a window from now`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday - 1.hours

        engine.onSystemTimeOrZoneChanged()

        assertThat(ring.ringing.value).isEqualTo(1L)
        assertThat(scheduler.autoSilence)
            .isEqualTo(Registration(sevenToday - 1.hours + ClockDefaults().alarmSilenceAfter, 1L))
    }

    @Test
    fun `a clock moved forward past the window closes the ring`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday + 1.hours

        engine.onSystemTimeOrZoneChanged()

        assertThat(ring.ringing.value).isNull()
        assertThat(states.state(1L).ringingSince).isNull()
        assertThat(scheduler.autoSilence).isNull()
    }

    @Test
    fun `a snooze the resolver drops takes its notification with it`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        states.save(
            ringState(snoozedUntil = sevenToday + 9.minutes, snoozeCount = 1, handledOccurrence = sevenToday),
        )
        wallClock.instant = sevenToday + 2.hours
        val engine = engine(dir)

        engine.reschedule()

        assertThat(notifier.cleared).contains(1L)
    }

    @Test
    fun `a clock moved back re-anchors the ring once, so toggling the setting buys nothing`(
        @TempDir dir: Path,
    ) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        val moved = sevenToday - 1.hours
        wallClock.instant = moved

        engine.onSystemTimeOrZoneChanged()
        wallClock.instant = moved + 4.minutes
        engine.setAlarmSilenceAfter(25)
        engine.setAlarmSilenceAfter(5)

        assertThat(states.state(1L).ringingSince).isEqualTo(moved)
        assertThat(scheduler.autoSilence).isEqualTo(Registration(moved + 5.minutes, 1L))
    }

    @Test
    fun `a backstop queued behind a raised window does not end the ring`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        wallClock.instant = sevenToday
        val engine = engine(dir)
        engine.setAlarmSilenceAfter(5)
        engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
        wallClock.instant = sevenToday + 5.minutes

        engine.setAlarmSilenceAfter(25)
        engine.onAutoSilence(1L)

        assertThat(ring.ringing.value).isEqualTo(1L)
        assertThat(scheduler.autoSilence).isEqualTo(Registration(sevenToday + 25.minutes, 1L))
    }

    // --- upcoming() ---

    @Test
    fun `upcoming is sorted by next fire, nulls last, ties broken by id`(@TempDir dir: Path) = runTest {
        givenAlarm(id = 1L, hour = 9)
        givenAlarm(id = 2L, hour = 7)
        givenAlarm(id = 3L, hour = 7)
        givenAlarm(id = 4L, hour = 6, enabled = false)
        val engine = engine(dir)

        val upcoming = engine.upcoming().first()

        assertThat(upcoming.map { it.alarm.id }).containsExactly(2L, 3L, 1L, 4L).inOrder()
    }

    @Test
    fun `a disabled alarm is upcoming with no next fire at all`(@TempDir dir: Path) = runTest {
        givenAlarm(enabled = false)
        val engine = engine(dir)

        val entry = engine.upcoming().first().single()

        assertThat(entry.nextFire).isNull()
        assertThat(entry.source).isEqualTo(FireSource.NONE)
    }

    @Test
    fun `a snoozed alarm is upcoming at its snooze instant`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
        val snoozeAt = wallClock.instant + 5.minutes
        states.save(ringState(snoozedUntil = snoozeAt, snoozeCount = 1))
        val engine = engine(dir)

        val entry = engine.upcoming().first().single()

        assertThat(entry.source).isEqualTo(FireSource.SNOOZE)
        assertThat(entry.nextFire).isEqualTo(snoozeAt)
    }

    @Test
    fun `collecting upcoming writes nothing`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true)
        val engine = engine(dir)
        val before = stateDao.stored
        val writesBefore = stateDao.writes

        engine.upcoming().first()

        assertThat(stateDao.writes).isEqualTo(writesBefore)
        assertThat(stateDao.stored).isEqualTo(before)
    }

    @Test
    fun `adding an alarm re-emits upcoming with it`(@TempDir dir: Path) = runTest {
        givenAlarm(id = 1L, hour = 7)
        val engine = engine(dir)

        engine.upcoming().test {
            assertThat(awaitItem().map { it.alarm.id }).containsExactly(1L)

            alarms.create(AlarmDraft(time = TimeOfDay(9, 0)))

            assertThat(awaitItem().map { it.alarm.id }).containsExactly(1L, 2L).inOrder()
            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- regression: the single ring slot and the single auto-silence slot ---

    @Test
    fun `dismissing a snoozed alarm leaves a different, ringing alarm ringing`(@TempDir dir: Path) =
        runTest {
            val eightToday = offsetInstant("2026-06-10T08:00+02:00")
            givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY, snoozeMinutes = 120)
            givenAlarm(id = 2L, hour = 8, repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday
            val engine = engine(dir)
            engine.onFire(alarmId = 1L, scheduledFor = sevenToday)
            engine.snooze(1L)
            wallClock.instant = eightToday
            engine.onFire(alarmId = 2L, scheduledFor = eightToday)

            // From alarm 1's *snoozed* notification, while alarm 2 is ringing.
            engine.dismiss(1L)

            assertThat(ring.ringing.value).isEqualTo(2L)
            assertThat(states.state(2L).ringingSince).isEqualTo(eightToday)
            assertThat(scheduler.autoSilence)
                .isEqualTo(Registration(eightToday + ClockDefaults().alarmSilenceAfter, 2L))
            assertThat(states.state(1L).snoozedUntil).isNull()
            assertThat(notifier.cleared).contains(1L)
        }

    @Test
    fun `a reschedule that races a fire waits for it instead of overwriting it`(@TempDir dir: Path) =
        runTest {
            givenAlarm(repeatDays = RepeatDays.EVERY_DAY)
            wallClock.instant = sevenToday
            val gate = CompletableDeferred<Unit>()
            val engine = AlarmEngine(
                alarms = alarms,
                states = GatedStateRepository(states, gate),
                settings = settings(dir),
                scheduler = scheduler,
                ring = ring,
                notifier = notifier,
                rebootRepair = rebootRepair,
                wallClock = wallClock,
                zones = zones,
                holidays = de.jeanlucmakiola.clockula.testing.FakeHolidayRepository(),
            )

            val firing = launch { engine.onFire(alarmId = 1L, scheduledFor = sevenToday) }
            runCurrent()
            // A cold start caused by this very broadcast, arriving mid-cycle.
            val racing = launch { engine.reschedule() }
            runCurrent()

            // It made no progress at all: the engine is serialised, so it cannot
            // read the pre-ring state and write it back over the ring.
            assertThat(scheduler.next).isNull()

            gate.complete(Unit)
            firing.join()
            racing.join()

            assertThat(states.state(1L).ringingSince).isEqualTo(sevenToday)
            assertThat(states.state(1L).handledOccurrence).isEqualTo(sevenToday)
            assertThat(ring.ringing.value).isEqualTo(1L)
        }

    // --- M5: upcoming(refresh) (D8) ---

    @Test
    fun `upcoming with its default refresh still re-emits on a repository change`(@TempDir dir: Path) =
        runTest {
            givenAlarm(id = 1L, hour = 7)
            val engine = engine(dir)

            engine.upcoming().test {
                assertThat(awaitItem().map { it.nextFire }).containsExactly(sevenToday)

                alarms.create(AlarmDraft(time = TimeOfDay(6, 0)))

                assertThat(awaitItem().map { it.nextFire })
                    .containsExactly(offsetInstant("2026-06-10T06:00+02:00"), sevenToday)
                    .inOrder()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a refresh re-resolves against the new now, with no repository change`(@TempDir dir: Path) =
        runTest {
            givenAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY)
            val snoozeAt = wallClock.instant + 5.minutes
            states.save(ringState(snoozedUntil = snoozeAt, snoozeCount = 1))
            val engine = engine(dir)
            val refresh = MutableSharedFlow<Unit>(replay = 1)
            refresh.emit(Unit)

            engine.upcoming(refresh).test {
                val snoozed = awaitItem().single()
                assertThat(snoozed.source to snoozed.nextFire).isEqualTo(FireSource.SNOOZE to snoozeAt)

                // The snooze lapses with the passage of time alone: nothing was written.
                wallClock.advance(20.minutes)
                refresh.emit(Unit)

                val lapsed = awaitItem().single()
                assertThat(lapsed.source to lapsed.nextFire)
                    .isEqualTo(FireSource.OCCURRENCE to sevenToday)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `collecting upcoming across several refreshes writes nothing`(@TempDir dir: Path) = runTest {
        givenAlarm(repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = true)
        val engine = engine(dir)
        val before = stateDao.stored
        val writesBefore = stateDao.writes
        val refresh = MutableSharedFlow<Unit>(replay = 1)
        refresh.emit(Unit)

        engine.upcoming(refresh).test {
            awaitItem()
            repeat(3) {
                wallClock.advance(1.minutes)
                refresh.emit(Unit)
                awaitItem()
            }
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(stateDao.writes).isEqualTo(writesBefore)
        assertThat(stateDao.stored).isEqualTo(before)
    }
}

/**
 * An [AlarmStateRepository] that parks its *first* [ringing] call until [gate] is
 * completed — which is a read-modify-write caught exactly half-way through, so a
 * second caller either waits for the engine's lock or corrupts it.
 */
private class GatedStateRepository(
    private val delegate: AlarmStateRepository,
    private val gate: CompletableDeferred<Unit>,
) : AlarmStateRepository by delegate {

    private var parked = false

    override suspend fun ringing(): AlarmRingState? {
        if (!parked) {
            parked = true
            gate.await()
        }
        return delegate.ringing()
    }
}
