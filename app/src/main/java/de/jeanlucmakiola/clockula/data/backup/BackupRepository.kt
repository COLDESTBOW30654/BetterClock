package de.jeanlucmakiola.clockula.data.backup

import de.jeanlucmakiola.clockula.domain.backup.BackupAlarm
import de.jeanlucmakiola.clockula.domain.backup.BackupHolidayOverride
import de.jeanlucmakiola.clockula.domain.backup.BackupRepeatTemplate
import de.jeanlucmakiola.clockula.domain.backup.BackupTimer
import de.jeanlucmakiola.clockula.domain.backup.BackupWorldClock

/** Reads/writes the Room-backed record types a backup carries — no settings, no ring state. */
interface BackupRepository {
    suspend fun alarmsSnapshot(): List<BackupAlarm>
    suspend fun timersSnapshot(): List<BackupTimer>
    suspend fun worldClocksSnapshot(): List<BackupWorldClock>
    suspend fun repeatTemplatesSnapshot(): List<BackupRepeatTemplate>
    suspend fun holidayOverridesSnapshot(): List<BackupHolidayOverride>

    /** Deletes every alarm, timer, world clock, template and manual override, recreating atomically. */
    suspend fun replaceAll(
        alarms: List<BackupAlarm>,
        timers: List<BackupTimer>,
        worldClocks: List<BackupWorldClock>,
        repeatTemplates: List<BackupRepeatTemplate> = emptyList(),
        holidayOverrides: List<BackupHolidayOverride> = emptyList(),
    )
}
