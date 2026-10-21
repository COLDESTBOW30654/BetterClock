package de.jeanlucmakiola.clockula.data.backup

import de.jeanlucmakiola.clockula.data.alarms.AlarmEntity
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.timers.TimerEntity
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockEntity
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.backup.BackupAlarm
import de.jeanlucmakiola.clockula.domain.backup.BackupTimer
import de.jeanlucmakiola.clockula.domain.backup.BackupWorldClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads through the three repository interfaces, same as any other caller —
 * no need to touch a DAO just to look at the current state. Writing a whole
 * new set is a different shape (one atomic replace, fresh ids and
 * timestamps) that none of the three repositories' narrower verbs offer, so
 * that side goes straight to [BackupDao].
 */
@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val alarms: AlarmRepository,
    private val timers: TimerRepository,
    private val worldClocks: WorldClockRepository,
    private val backupDao: BackupDao,
    private val wallClock: WallClock,
) : BackupRepository {

    override suspend fun alarmsSnapshot(): List<BackupAlarm> =
        alarms.alarms().first().map { it.toBackup() }

    override suspend fun timersSnapshot(): List<BackupTimer> =
        timers.timers().first().map { it.toBackup() }

    override suspend fun worldClocksSnapshot(): List<BackupWorldClock> =
        worldClocks.worldClocks().first().map { it.toBackup() }

    override suspend fun replaceAll(
        alarms: List<BackupAlarm>,
        timers: List<BackupTimer>,
        worldClocks: List<BackupWorldClock>,
    ) {
        val now = wallClock.now().toEpochMilliseconds()
        backupDao.replaceAll(
            alarms = alarms.map { it.toEntity(now) },
            timers = timers.map { it.toEntity(now) },
            worldClocks = worldClocks.map { it.toEntity() },
        )
    }
}

private fun Alarm.toBackup() = BackupAlarm(
    time = time,
    label = label,
    enabled = enabled,
    repeatDays = repeatDays,
    skipNextOccurrence = skipNextOccurrence,
    ringtoneUri = ringtoneUri,
    vibrate = vibrate,
    snoozeMinutes = snoozeMinutes,
    snoozeLimit = snoozeLimit,
    volumeRampSeconds = volumeRampSeconds,
    dismissChallenge = dismissChallenge,
    deleteAfterUse = deleteAfterUse,
    scheduledDate = scheduledDate,
    pause = pause,
)

private fun Timer.toBackup() = BackupTimer(
    label = label,
    duration = duration,
    ringtoneUri = ringtoneUri,
    sortOrder = sortOrder,
    deleteAfterUse = deleteAfterUse,
)

private fun WorldClock.toBackup() = BackupWorldClock(zoneId = zoneId, label = label, sortOrder = sortOrder)

/** Fresh id (autogenerate), fresh timestamps — a backup carries neither (`docs/BACKUP.md`). */
private fun BackupAlarm.toEntity(nowMillis: Long) = AlarmEntity(
    id = 0L,
    hour = time.hour,
    minute = time.minute,
    label = label,
    enabled = enabled,
    repeatDays = repeatDays.mask,
    skipNextOccurrence = skipNextOccurrence,
    ringtoneUri = ringtoneUri,
    vibrate = vibrate,
    snoozeMinutes = snoozeMinutes,
    snoozeLimit = snoozeLimit,
    volumeRampSeconds = volumeRampSeconds,
    dismissChallenge = dismissChallenge?.name,
    createdAt = nowMillis,
    updatedAt = nowMillis,
    deleteAfterUse = deleteAfterUse,
    scheduledDate = scheduledDate?.toEpochDay(),
    pauseStart = pause?.start?.toEpochDay(),
    pauseEnd = pause?.end?.toEpochDay(),
)

/** Imported timers always land IDLE with the full configured duration (`docs/BACKUP.md`). */
private fun BackupTimer.toEntity(nowMillis: Long) = TimerEntity(
    id = 0L,
    label = label,
    durationMillis = duration.inWholeMilliseconds,
    state = TimerState.IDLE.name,
    remainingMillis = duration.inWholeMilliseconds,
    startedAtElapsedRealtimeMillis = null,
    endsAtElapsedRealtimeMillis = null,
    endsAtWallClockMillis = null,
    ringtoneUri = ringtoneUri,
    sortOrder = sortOrder,
    createdAt = nowMillis,
    updatedAt = nowMillis,
    deleteAfterUse = deleteAfterUse,
)

private fun BackupWorldClock.toEntity() = WorldClockEntity(id = 0L, zoneId = zoneId, label = label, sortOrder = sortOrder)
