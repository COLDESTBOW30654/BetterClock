package de.jeanlucmakiola.clockula.backup

import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.bedtime.BedtimeEngine
import de.jeanlucmakiola.clockula.data.backup.BackupRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.backup.BackupContent
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.timer.TimerEngine
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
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
    private val alarmEngine: AlarmEngine,
    private val timerEngine: TimerEngine,
    private val bedtimeEngine: BedtimeEngine,
    private val wallClock: WallClock,
) {

    /** The current state, as a document ready for [de.jeanlucmakiola.clockula.data.backup.BackupCodec.encode]. */
    suspend fun export(): BackupContent = BackupContent(
        exportedAt = wallClock.now(),
        alarms = repository.alarmsSnapshot(),
        timers = repository.timersSnapshot(),
        worldClocks = repository.worldClocksSnapshot(),
        settings = settingsSnapshot(),
        repeatTemplates = repository.repeatTemplatesSnapshot(),
        holidayOverrides = repository.holidayOverridesSnapshot(),
    )

    /** Replace settings and rows, then reconcile the platform services. */
    suspend fun import(content: BackupContent) {
        val previousSettings = settingsSnapshot()
        var settingsApplied = false
        var rowsReplaced = false
        var ringSuspended = false
        var failure: Throwable? = null
        try {
            withContext(NonCancellable) {
                settings.applyBackup(content.settings)
                settingsApplied = true
            }
            // Pause actuators without deleting their rows. If Room rejects the
            // replacement, the old ring and running timers can be resumed.
            alarmEngine.suspendRingForImport()
            ringSuspended = true
            timerEngine.suspendForImport()
            withContext(NonCancellable) {
                repository.replaceAll(
                    alarms = content.alarms,
                    timers = content.timers,
                    worldClocks = content.worldClocks,
                    repeatTemplates = content.repeatTemplates,
                    holidayOverrides = content.holidayOverrides,
                )
                rowsReplaced = true
            }
        } catch (caught: Throwable) {
            failure = caught
        } finally {
            withContext(NonCancellable) {
                if (!rowsReplaced && settingsApplied) {
                    try {
                        settings.applyBackup(previousSettings)
                    } catch (rollbackFailure: Throwable) {
                        failure?.addSuppressed(rollbackFailure)
                    }
                }
                // The database transaction either committed in full or left its
                // old rows. In both cases refresh every platform registration.
                try {
                    if (!rowsReplaced && ringSuspended) alarmEngine.resumeRingingIfAny()
                    alarmEngine.reschedule()
                } catch (reconcileFailure: Throwable) {
                    val reported = if (rowsReplaced) {
                        IllegalStateException("backup imported, but alarm scheduling could not be refreshed", reconcileFailure)
                    } else {
                        reconcileFailure
                    }
                    if (failure == null) failure = reported else failure?.addSuppressed(reported)
                }
                try {
                    timerEngine.resync()
                } catch (reconcileFailure: Throwable) {
                    val reported = if (rowsReplaced) {
                        IllegalStateException("backup imported, but timer scheduling could not be refreshed", reconcileFailure)
                    } else {
                        reconcileFailure
                    }
                    if (failure == null) failure = reported else failure?.addSuppressed(reported)
                }
                // The bedtime settings came with the rest (or were rolled back
                // with them), so the slot and the Do Not Disturb rule follow.
                // Its platform calls are guarded already; a failure here is
                // not a failed import. The engine compares against what was
                // stored before (after a rollback, the same again), so only a
                // real change to the schedule or the rule re-asserts the mode.
                val previousBedtime = previousSettings.bedtime
                if (settingsApplied && previousBedtime != null) {
                    runCatching { bedtimeEngine.resyncAfterRestore(previousBedtime) }
                }
            }
        }
        failure?.let { throw it }
    }

    private suspend fun settingsSnapshot(): BackupSettings {
        val appearance = settings.appearance.first()
        return BackupSettings(
            themeMode = settings.themeMode.first(),
            dynamicColor = settings.dynamicColor.first(),
            defaults = settings.currentDefaults(),
            timerPresets = settings.timerPresets.first(),
            worldClockSeconds = settings.worldClockSeconds.first(),
            compactHomeClock = settings.compactHomeClock.first(),
            quickTileDuration = settings.quickTileDuration.first(),
            weekStart = settings.weekStart.first(),
            bedtime = settings.currentBedtime(),
            density = appearance.density,
            actionStyle = appearance.actionStyle,
            reduceMotion = appearance.reduceMotion,
            timerInput = settings.timerInput.first(),
            designStyle = settings.designStyle.first(),
            liquidGlass = settings.liquidGlass.first(),
            miuixDynamicColor = settings.miuixDynamicColor.first(),
            globalAlarmProgramJson = settings.globalAlarmProgramJson.first(),
            holidaySyncUrl = settings.holidaySyncUrl.first(),
            holidayAutoSync = settings.holidayAutoSync.first(),
            holidayOffKeywords = settings.holidayOffKeywords.first(),
            holidayWorkKeywords = settings.holidayWorkKeywords.first(),
        )
    }
}
