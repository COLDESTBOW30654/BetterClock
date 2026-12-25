package de.jeanlucmakiola.clockula.data.backup

import de.jeanlucmakiola.clockula.data.alarms.AlarmEntity
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.holidays.HolidayEntryEntity
import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.data.repeat.RepeatRuleCodec
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateEntity
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateRepository
import de.jeanlucmakiola.clockula.data.timers.TimerEntity
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockEntity
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.backup.BackupAlarm
import de.jeanlucmakiola.clockula.domain.backup.BackupHolidayOverride
import de.jeanlucmakiola.clockula.domain.backup.BackupRepeatTemplate
import de.jeanlucmakiola.clockula.domain.backup.BackupTimer
import de.jeanlucmakiola.clockula.domain.backup.BackupWorldClock
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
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
    private val repeatTemplates: RepeatTemplateRepository,
    private val holidays: HolidayRepository,
    private val backupDao: BackupDao,
    private val wallClock: WallClock,
) : BackupRepository {

    override suspend fun alarmsSnapshot(): List<BackupAlarm> =
        alarms.alarms().first().map { it.toBackup() }

    override suspend fun timersSnapshot(): List<BackupTimer> =
        timers.timers().first().map { it.toBackup() }

    override suspend fun worldClocksSnapshot(): List<BackupWorldClock> =
        worldClocks.worldClocks().first().map { it.toBackup() }

    override suspend fun repeatTemplatesSnapshot(): List<BackupRepeatTemplate> =
        repeatTemplates.all().map { BackupRepeatTemplate(name = it.name, root = it.root) }

    override suspend fun holidayOverridesSnapshot(): List<BackupHolidayOverride> =
        holidays.manualOverridesSnapshot().map { BackupHolidayOverride(date = it.date, kind = it.kind, name = it.name) }

    override suspend fun replaceAll(
        alarms: List<BackupAlarm>,
        timers: List<BackupTimer>,
        worldClocks: List<BackupWorldClock>,
        repeatTemplates: List<BackupRepeatTemplate>,
        holidayOverrides: List<BackupHolidayOverride>,
    ) {
        val now = wallClock.now().toEpochMilliseconds()
        backupDao.replaceAll(
            alarms = alarms.map { it.toEntity(now) },
            timers = timers.map { it.toEntity(now) },
            worldClocks = worldClocks.map { it.toEntity() },
            repeatTemplates = repeatTemplates.map {
                RepeatTemplateEntity(
                    id = 0L,
                    name = it.name,
                    ruleJson = RepeatRuleCodec.encodeCondition(it.root),
                    createdAt = now,
                    updatedAt = now,
                )
            },
            manualHolidayOverrides = holidayOverrides.map {
                HolidayEntryEntity(
                    epochDay = it.date.toEpochDay(),
                    source = HolidaySource.MANUAL.name,
                    kind = it.kind.name,
                    name = it.name,
                    calendarId = null,
                    updatedAt = now,
                )
            },
        )
    }
}

private fun Alarm.toBackup() = BackupAlarm(
    time = time,
    label = label,
    enabled = enabled,
    repeatDays = RepeatRule.legacyMask(repeatRule),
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
    repeatRule = repeatRule,
    useGlobalRules = useGlobalRules,
    disabledByGlobalRule = disabledByGlobalRule,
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
    repeatDays = RepeatRule.legacyMask(repeatRule).mask,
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
    repeatRuleJson = RepeatRuleCodec.encodeRule(repeatRule),
    useGlobalRules = useGlobalRules,
    disabledByGlobalRule = disabledByGlobalRule?.takeIf(String::isNotBlank),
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
