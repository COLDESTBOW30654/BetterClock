package de.jeanlucmakiola.clockula.backup

import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.backup.BackupRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.backup.BackupContent
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.timer.TimerEngine
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates a whole-state export/import, the same way [AlarmEngine] and
 * [TimerEngine] orchestrate their own domains: plain Kotlin, no Android
 * import, every write going through the repositories and the two engines
 * rather than around them. `ui/settings/BackupViewModel.kt` is the only
 * caller; it owns the SAF file picking ([BackupFiles] does the I/O).
 */
@Singleton
class BackupEngine @Inject constructor(
    private val repository: BackupRepository,
    private val settings: SettingsPrefs,
    private val timers: TimerRepository,
    private val alarmEngine: AlarmEngine,
    private val timerEngine: TimerEngine,
    private val wallClock: WallClock,
) {

    /** The current state, as a document ready for [de.jeanlucmakiola.clockula.data.backup.BackupCodec.encode]. */
    suspend fun export(): BackupContent = BackupContent(
        exportedAt = wallClock.now(),
        alarms = repository.alarmsSnapshot(),
        timers = repository.timersSnapshot(),
        worldClocks = repository.worldClocksSnapshot(),
        settings = settingsSnapshot(),
    )

    /**
     * Replaces every alarm, timer and world clock, and every setting the
     * backup carries. Before the replace: a ringing alarm is dismissed (the
     * same `stopRingIfRinging` step `AlarmsViewModel` takes before disabling
     * one) and every running timer is deleted through [TimerEngine], so the
     * import can never strand a live ring session mid-replace. After it:
     * both engines are told to re-resolve, so the imported state is live
     * immediately rather than waiting for the next unrelated trigger.
     */
    suspend fun import(content: BackupContent) {
        stopRingingAlarmIfAny()
        deleteRunningTimers()

        repository.replaceAll(content.alarms, content.timers, content.worldClocks)
        applySettings(content.settings)

        alarmEngine.reschedule()
        timerEngine.resync()
    }

    private suspend fun settingsSnapshot(): BackupSettings = BackupSettings(
        themeMode = settings.themeMode.first(),
        dynamicColor = settings.dynamicColor.first(),
        defaults = settings.currentDefaults(),
        timerPresets = settings.timerPresets.first(),
    )

    private suspend fun applySettings(backup: BackupSettings) {
        settings.setThemeMode(backup.themeMode)
        settings.setDynamicColor(backup.dynamicColor)
        settings.setSnoozeMinutes(backup.defaults.snoozeMinutes)
        settings.setSnoozeLimit(backup.defaults.snoozeLimit)
        settings.setVibrate(backup.defaults.vibrate)
        settings.setVolumeRampSeconds(backup.defaults.volumeRampSeconds)
        settings.setAlarmRingtoneUri(backup.defaults.alarmRingtoneUri)
        settings.setTimerRingtoneUri(backup.defaults.timerRingtoneUri)
        settings.setDismissChallenge(backup.defaults.dismissChallenge)
        settings.setTimerDuration(backup.defaults.timerDuration)
        settings.setHomeZoneId(backup.defaults.homeZoneId)
        settings.setTimerPresets(backup.timerPresets)
    }

    private suspend fun stopRingingAlarmIfAny() {
        val ringingId = alarmEngine.ringSession()?.alarm?.id ?: return
        alarmEngine.dismiss(ringingId)
    }

    private suspend fun deleteRunningTimers() {
        val runningIds = timers.timers().first().filter { it.state == TimerState.RUNNING }.map { it.id }
        for (id in runningIds) timerEngine.delete(id)
    }
}
