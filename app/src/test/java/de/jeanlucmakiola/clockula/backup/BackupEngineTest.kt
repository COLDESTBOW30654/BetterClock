package de.jeanlucmakiola.clockula.backup

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.backup.BackupAlarm
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.RingEvent
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.backupHarness
import de.jeanlucmakiola.clockula.testing.idleTimer
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import de.jeanlucmakiola.floret.prefs.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.DayOfWeek
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * [BackupEngine] over the real engines and repositories: proves export then
 * import round-trips configuration, that ring state is never part of it, that
 * a ringing alarm and running timers are cleared before the replace, and that
 * both engines are told to re-resolve afterwards.
 */
class BackupEngineTest {

    @Test
    fun `export then import reproduces the same alarms, timers, world clocks and settings`(
        @TempDir tempDir: Path,
    ) = runTest {
        val source = backupHarness(tempDir.resolve("source").also { it.toFile().mkdirs() })
        source.givenAlarm(
            alarmAt(id = 1L, hour = 7, minute = 30, repeatDays = RepeatDays.WEEKDAYS, label = "Gym"),
        )
        source.givenTimer(idleTimer(id = 1L, duration = 10.minutes, label = "Pasta"))
        source.givenWorldClock(WorldClock(id = 1L, zoneId = "Europe/Berlin", label = "Home", sortOrder = 0))
        source.settings.setThemeMode(ThemeMode.DARK)
        source.settings.setSnoozeMinutes(7)
        source.settings.setHomeZoneId("America/New_York")
        source.settings.setWorldClockSeconds(true)
        source.settings.setWeekStart(WeekStartPref.Day(DayOfWeek.MONDAY))
        source.settings.setTimerInput(TimerInput.FIELDS)
        source.settings.setCompactHomeClock(true)

        val exported = source.backupEngine.export()

        // A fresh install: a different harness, empty of everything the export carries.
        val target = backupHarness(tempDir.resolve("target").also { it.toFile().mkdirs() })
        target.backupEngine.import(exported)

        val alarm = target.storedAlarms().single()
        assertThat(alarm.time).isEqualTo(TimeOfDay(7, 30))
        assertThat(alarm.repeatDays).isEqualTo(RepeatDays.WEEKDAYS)
        assertThat(alarm.label).isEqualTo("Gym")

        val timer = target.storedTimers().single()
        assertThat(timer.label).isEqualTo("Pasta")
        assertThat(timer.duration).isEqualTo(10.minutes)
        assertThat(timer.state).isEqualTo(TimerState.IDLE)
        assertThat(timer.remaining).isEqualTo(10.minutes)

        val worldClock = target.storedWorldClocks().single()
        assertThat(worldClock.zoneId).isEqualTo("Europe/Berlin")
        assertThat(worldClock.label).isEqualTo("Home")

        assertThat(target.settings.themeMode.first()).isEqualTo(ThemeMode.DARK)
        assertThat(target.settings.currentDefaults().snoozeMinutes).isEqualTo(7)
        assertThat(target.settings.currentDefaults().homeZoneId).isEqualTo("America/New_York")
        assertThat(target.settings.worldClockSeconds.first()).isTrue()
        assertThat(target.settings.weekStart.first()).isEqualTo(WeekStartPref.Day(DayOfWeek.MONDAY))
        assertThat(target.settings.compactHomeClock.first()).isTrue()
        assertThat(target.settings.timerInput.first()).isEqualTo(TimerInput.FIELDS)
    }

    @Test
    fun `the bedtime schedule round-trips and is applied on import`(@TempDir tempDir: Path) = runTest {
        val source = backupHarness(tempDir.resolve("bedtimeSource").also { it.toFile().mkdirs() })
        source.bedtimeEngine.update {
            it.copy(enabled = true, bedtime = TimeOfDay(23, 0), wakeTime = TimeOfDay(7, 0), reminderMinutes = 15)
        }

        val exported = source.backupEngine.export()

        val target = backupHarness(tempDir.resolve("bedtimeTarget").also { it.toFile().mkdirs() })
        target.backupEngine.import(exported)

        val restored = target.settings.currentBedtime()
        assertThat(restored.enabled).isTrue()
        assertThat(restored.bedtime).isEqualTo(TimeOfDay(23, 0))
        assertThat(restored.reminderMinutes).isEqualTo(15)
        // The device's own rule and slot follow the restored settings: 05:00
        // is inside last night's window, so the mode is on until 07:00.
        assertThat(target.bedtimeMode.rule).isEqualTo(restored)
        assertThat(target.bedtimeMode.on).isTrue()
        assertThat(target.bedtimeScheduler.armedAt).isEqualTo(instantAt(BERLIN, "2026-06-10T07:00"))
    }

    @Test
    fun `a backup from before bedtime existed keeps the current bedtime`(@TempDir tempDir: Path) = runTest {
        val harness = backupHarness(tempDir.resolve("bedtimeKept").also { it.toFile().mkdirs() })
        harness.bedtimeEngine.update { it.copy(enabled = true, bedtime = TimeOfDay(23, 0), wakeTime = TimeOfDay(7, 0)) }
        val before = harness.settings.currentBedtime()
        val ruleBefore = harness.bedtimeMode.rule

        harness.backupEngine.import(harness.backupEngine.export().let { it.copy(settings = it.settings.copy(bedtime = null)) })

        assertThat(harness.settings.currentBedtime()).isEqualTo(before)
        assertThat(harness.bedtimeMode.rule).isEqualTo(ruleBefore)
    }

    @Test
    fun `restoring a reminder-only change leaves a hand-switched mode alone`(@TempDir tempDir: Path) = runTest {
        val harness = backupHarness(tempDir.resolve("bedtimeManual").also { it.toFile().mkdirs() })
        harness.bedtimeEngine.update { it.copy(enabled = true, bedtime = TimeOfDay(23, 0), wakeTime = TimeOfDay(7, 0)) }
        // 05:00 is inside last night's window; the user switched it off by hand.
        harness.bedtimeMode.on = false
        val exported = harness.backupEngine.export()

        harness.backupEngine.import(
            exported.copy(settings = exported.settings.copy(bedtime = exported.settings.bedtime!!.copy(reminderMinutes = 30))),
        )

        assertThat(harness.bedtimeMode.on).isFalse()
    }

    @Test
    fun `import never carries ring state`(@TempDir tempDir: Path) = runTest {
        val source = backupHarness(tempDir.resolve("source2").also { it.toFile().mkdirs() })
        source.givenAlarm(alarmAt(id = 1L, hour = 7, minute = 0, repeatDays = RepeatDays.EVERY_DAY))
        source.givenRinging(1L, instantAt(BERLIN, "2026-06-10T07:00"))
        assertThat(source.alarmEngine.ringSession()).isNotNull()

        val exported = source.backupEngine.export()
        assertThat(exported.alarms.single()).isInstanceOf(BackupAlarm::class.java)

        val target = backupHarness(tempDir.resolve("target2").also { it.toFile().mkdirs() })
        target.backupEngine.import(exported)
        assertThat(target.alarmEngine.ringSession()).isNull()
    }

    @Test
    fun `import dismisses a ringing alarm before replacing it`(@TempDir tempDir: Path) = runTest {
        val harness = backupHarness(tempDir.resolve("ringing").also { it.toFile().mkdirs() })
        harness.givenAlarm(alarmAt(id = 1L, hour = 7, minute = 0, repeatDays = RepeatDays.EVERY_DAY))
        harness.givenRinging(1L, instantAt(BERLIN, "2026-06-10T07:00"))
        assertThat(harness.alarmEngine.ringSession()?.alarm?.id).isEqualTo(1L)

        val replacement = harness.backupEngine.export().copy(alarms = emptyList())
        harness.backupEngine.import(replacement)

        assertThat(harness.ring.events).contains(RingEvent.Stopped(1L))
        assertThat(harness.alarmEngine.ringSession()).isNull()
    }

    @Test
    fun `import deletes running timers before replacing them`(@TempDir tempDir: Path) = runTest {
        val harness = backupHarness(tempDir.resolve("runningTimer").also { it.toFile().mkdirs() })
        harness.givenTimer(runningTimerWith(id = 1L, left = 2.minutes, elapsedNow = 1_000.seconds))
        assertThat(harness.storedTimers().single().state).isEqualTo(TimerState.RUNNING)

        val replacement = harness.backupEngine.export().copy(timers = emptyList())
        harness.backupEngine.import(replacement)

        assertThat(harness.storedTimers()).isEmpty()
    }

    @Test
    fun `import reschedules alarms with the system`(@TempDir tempDir: Path) = runTest {
        val harness = backupHarness(
            tempDir.resolve("reschedule").also { it.toFile().mkdirs() },
            now = instantAt(BERLIN, "2026-06-10T05:00"),
        )
        val content = harness.backupEngine.export().copy(
            alarms = listOf(
                BackupAlarm(
                    time = TimeOfDay(7, 0),
                    label = "Wake up",
                    enabled = true,
                    repeatDays = RepeatDays.NONE,
                    skipNextOccurrence = false,
                    ringtoneUri = null,
                    vibrate = null,
                    snoozeMinutes = null,
                    snoozeLimit = null,
                    volumeRampSeconds = null,
                    dismissChallenge = null,
                    deleteAfterUse = false,
                ),
            ),
        )

        harness.backupEngine.import(content)

        assertThat(harness.alarmScheduler.next).isNotNull()
        assertThat(harness.alarmScheduler.next?.fireAt).isEqualTo(instantAt(BERLIN, "2026-06-10T07:00"))
    }

    @Test
    fun `settings timer presets and dynamic colour round trip`(@TempDir tempDir: Path) = runTest {
        val source = backupHarness(tempDir.resolve("presetsSource").also { it.toFile().mkdirs() })
        source.settings.setDynamicColor(false)
        source.settings.setTimerPresets(listOf(1.minutes, 3.minutes, 9.minutes))

        val exported = source.backupEngine.export()
        assertThat(exported.settings.dynamicColor).isFalse()
        assertThat(exported.settings.timerPresets).containsExactly(1.minutes, 3.minutes, 9.minutes).inOrder()

        val target = backupHarness(tempDir.resolve("presetsTarget").also { it.toFile().mkdirs() })
        target.backupEngine.import(exported)

        assertThat(target.settings.dynamicColor.first()).isFalse()
        assertThat(target.settings.timerPresets.first())
            .containsExactly(1.minutes, 3.minutes, 9.minutes).inOrder()
    }

    @Test
    fun `failed database replace restores settings and the previous ring`(@TempDir tempDir: Path) = runTest {
        val harness = backupHarness(tempDir.resolve("failedReplace").also { it.toFile().mkdirs() })
        harness.givenAlarm(alarmAt(id = 1L, hour = 7, minute = 0, repeatDays = RepeatDays.EVERY_DAY))
        harness.givenRinging(1L, instantAt(BERLIN, "2026-06-10T07:00"))
        harness.settings.setThemeMode(ThemeMode.DARK)
        val replacement = harness.backupEngine.export().copy(
            alarms = emptyList(),
            settings = harness.backupEngine.export().settings.copy(themeMode = ThemeMode.LIGHT),
        )
        harness.backupDao.failureBeforeReplace = IllegalStateException("database unavailable")

        val failure = runCatching { harness.backupEngine.import(replacement) }.exceptionOrNull()

        assertThat(failure).isInstanceOf(IllegalStateException::class.java)
        assertThat(harness.storedAlarms()).hasSize(1)
        assertThat(harness.settings.themeMode.first()).isEqualTo(ThemeMode.DARK)
        assertThat(harness.alarmEngine.ringSession()?.alarm?.id).isEqualTo(1L)
        assertThat(harness.ring.events).contains(RingEvent.Stopped(1L))
        assertThat(harness.ring.events.last()).isEqualTo(RingEvent.Started(1L))
    }

}
