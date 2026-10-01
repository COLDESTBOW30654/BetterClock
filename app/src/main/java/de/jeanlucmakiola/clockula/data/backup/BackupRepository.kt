package de.jeanlucmakiola.clockula.data.backup

import de.jeanlucmakiola.clockula.domain.backup.BackupAlarm
import de.jeanlucmakiola.clockula.domain.backup.BackupTimer
import de.jeanlucmakiola.clockula.domain.backup.BackupWorldClock

/** Reads/writes the three Room-backed record types a backup carries — no settings, no ring state. */
interface BackupRepository {
    suspend fun alarmsSnapshot(): List<BackupAlarm>
    suspend fun timersSnapshot(): List<BackupTimer>
    suspend fun worldClocksSnapshot(): List<BackupWorldClock>

    /** Deletes every alarm, timer and world clock and re-creates them from the given config, atomically. */
    suspend fun replaceAll(
        alarms: List<BackupAlarm>,
        timers: List<BackupTimer>,
        worldClocks: List<BackupWorldClock>,
    )
}
