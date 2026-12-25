package de.jeanlucmakiola.clockula.data.backup

import de.jeanlucmakiola.clockula.data.repeat.RepeatRuleCodec
import de.jeanlucmakiola.clockula.domain.AlarmDates
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.ClockLimits
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.Zones
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.backup.BackupAlarm
import de.jeanlucmakiola.clockula.domain.backup.BackupContent
import de.jeanlucmakiola.clockula.domain.backup.BackupHolidayOverride
import de.jeanlucmakiola.clockula.domain.backup.BackupRepeatTemplate
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.backup.BackupTimer
import de.jeanlucmakiola.clockula.domain.backup.BackupWorldClock
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeEffects
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeLimits
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration
import de.jeanlucmakiola.floret.backup.BackupFormat
import de.jeanlucmakiola.floret.backup.BackupProblem
import de.jeanlucmakiola.floret.backup.BackupResult
import de.jeanlucmakiola.floret.backup.invalidBackup
import de.jeanlucmakiola.floret.backup.readBackup
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.ThemeMode
import de.jeanlucmakiola.floret.prefs.toEnum
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * The JSON wire format ↔ [BackupContent]. Pure Kotlin — no Android import —
 * so the round trip and every rejection path are JVM-unit-testable.
 * See `docs/BACKUP.md` for the schema this implements, including exactly
 * which fields are tolerant of being unknown/malformed and which reject the
 * whole file.
 */
object BackupCodec {

    /**
     * floret's envelope rules (format name, version range, size, byte-order
     * mark). The file is still stream-decoded into [BackupFile] in one pass,
     * which skips unknown content without holding it.
     */
    private val envelope = BackupFormat(
        name = BACKUP_FORMAT,
        version = BACKUP_VERSION,
        minVersion = BACKUP_MIN_VERSION,
        maxChars = BACKUP_MAX_BYTES,
    )
    private const val MAX_ALARMS = 10_000
    private const val MAX_TIMERS = 10_000
    private const val MAX_WORLD_CLOCKS = 1_000
    private const val MAX_LABEL_CHARS = 64 * 1_024
    private const val MAX_URI_CHARS = 64 * 1_024

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(content: BackupContent): String =
        json.encodeToString(BackupFile.serializer(), content.toFile())

    fun decode(input: String): BackupResult<BackupContent> {
        val text = when (val prepared = envelope.prepare(input)) {
            is BackupResult.Failure -> return prepared
            is BackupResult.Success -> prepared.value
        }
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            return BackupResult.Failure(BackupProblem.NOT_A_BACKUP, "not a valid backup file: ${e.message}")
        } catch (e: IllegalArgumentException) {
            return BackupResult.Failure(BackupProblem.NOT_A_BACKUP, "not a valid backup file: ${e.message}")
        }
        envelope.checkEnvelope(file.format, file.version)?.let { return it }
        return readBackup { file.toContent() }
    }

    // --- encode ---

    private fun BackupContent.toFile(): BackupFile = BackupFile(
        format = BACKUP_FORMAT,
        version = BACKUP_VERSION,
        exportedAtMillis = exportedAt.toEpochMilliseconds(),
        alarms = alarms.map { it.toDto() },
        timers = timers.map { it.toDto() },
        worldClocks = worldClocks.map { it.toDto() },
        settings = settings.toDto(),
        repeatTemplates = repeatTemplates.map {
            RepeatTemplateDto(name = it.name, ruleJson = RepeatRuleCodec.encodeCondition(it.root))
        },
        holidayOverrides = holidayOverrides.map {
            HolidayOverrideDto(date = it.date.toString(), kind = it.kind.name, name = it.name)
        },
    )

    private fun BackupAlarm.toDto() = AlarmDto(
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
        deleteAfterUse = deleteAfterUse,
        scheduledDate = scheduledDate?.toString(),
        pauseStart = pause?.start?.toString(),
        pauseEnd = pause?.end?.toString(),
        repeatRuleJson = RepeatRuleCodec.encodeRule(repeatRule),
        useGlobalRules = useGlobalRules,
        disabledByGlobalRule = disabledByGlobalRule,
    )

    private fun BackupTimer.toDto() = TimerDto(
        label = label,
        durationMillis = duration.inWholeMilliseconds,
        ringtoneUri = ringtoneUri,
        sortOrder = sortOrder,
        deleteAfterUse = deleteAfterUse,
    )

    private fun BackupWorldClock.toDto() = WorldClockDto(
        zoneId = zoneId,
        label = label,
        sortOrder = sortOrder,
    )

    private fun BackupSettings.toDto() = SettingsDto(
        themeMode = themeMode.name,
        dynamicColor = dynamicColor,
        snoozeMinutes = defaults.snoozeMinutes,
        snoozeLimit = defaults.snoozeLimit,
        vibrate = defaults.vibrate,
        volumeRampSeconds = defaults.volumeRampSeconds,
        alarmRingtoneUri = defaults.alarmRingtoneUri,
        timerRingtoneUri = defaults.timerRingtoneUri,
        timerVibrate = defaults.timerVibrate,
        timerVolumeRampSeconds = defaults.timerVolumeRampSeconds,
        dismissChallenge = defaults.dismissChallenge.name,
        homeZoneId = defaults.homeZoneId,
        alarmSilenceAfterMinutes = defaults.alarmSilenceAfterMinutes,
        timerSilenceAfterMinutes = defaults.timerSilenceAfterMinutes,
        volumeButtons = defaults.volumeButtons.name,
        automaticLocalClock = defaults.automaticLocalClock,
        worldClockSeconds = worldClockSeconds,
        compactHomeClock = compactHomeClock,
        timerPresets = timerPresets.map { it.inWholeMilliseconds },
        bedtime = bedtime?.toDto(),
        quickTileDurationMillis = quickTileDuration.inWholeMilliseconds,
        weekStart = weekStart.storageValue,
        density = density.name,
        actionStyle = actionStyle.name,
        timerInput = timerInput.name,
        reduceMotion = reduceMotion,
        designStyle = designStyle.name,
        liquidGlass = liquidGlass,
        miuixDynamicColor = miuixDynamicColor,
        globalAlarmProgramJson = globalAlarmProgramJson,
        holidaySyncUrl = holidaySyncUrl,
        holidayAutoSync = holidayAutoSync,
        holidayOffKeywords = holidayOffKeywords,
        holidayWorkKeywords = holidayWorkKeywords,
    )

    private fun BedtimeSettings.toDto() = BedtimeDto(
        enabled = enabled,
        bedtimeMinutes = bedtime.minutesOfDay,
        wakeMinutes = wakeTime.minutesOfDay,
        days = days.mask,
        reminderMinutes = reminderMinutes,
        grayscale = effects.grayscale,
        dimWallpaper = effects.dimWallpaper,
        darkTheme = effects.darkTheme,
        hideAlwaysOnDisplay = effects.hideAlwaysOnDisplay,
    )

    /**
     * Forgiving, like the other settings: an out-of-range time or reminder is
     * clamped rather than failing the import.
     */
    private fun BedtimeDto.toBedtime() = BedtimeSettings(
        enabled = enabled,
        bedtime = minutesToTime(bedtimeMinutes),
        wakeTime = minutesToTime(wakeMinutes),
        days = BedtimeLimits.nights(days),
        reminderMinutes = reminderMinutes.coerceIn(BedtimeLimits.REMINDER_MINUTES),
        effects = BedtimeEffects(
            grayscale = grayscale,
            dimWallpaper = dimWallpaper,
            darkTheme = darkTheme,
            hideAlwaysOnDisplay = hideAlwaysOnDisplay,
        ),
    )

    private fun minutesToTime(minutes: Int): TimeOfDay {
        val clamped = minutes.coerceIn(0, 24 * 60 - 1)
        return TimeOfDay(clamped / 60, clamped % 60)
    }

    // --- decode + validate ---

    private fun tooLarge(reason: String): Nothing = invalidBackup(reason, BackupProblem.TOO_LARGE)

    /** Strict about known fields: [invalidBackup] rejects the whole file. */
    private fun BackupFile.toContent(): BackupContent {
        if (alarms.size > MAX_ALARMS || timers.size > MAX_TIMERS || worldClocks.size > MAX_WORLD_CLOCKS) {
            tooLarge("backup contains too many records")
        }

        val alarms = mutableListOf<BackupAlarm>()
        for ((index, dto) in this.alarms.withIndex()) {
            if (dto.hour !in 0..23 || dto.minute !in 0..59) {
                invalidBackup("alarms[$index]: hour/minute out of range (${dto.hour}:${dto.minute})")
            }
            if (dto.label.length > MAX_LABEL_CHARS || (dto.ringtoneUri?.length ?: 0) > MAX_URI_CHARS) {
                tooLarge("alarms[$index]: label or ringtone URI is too long")
            }
            val repeatDays = RepeatDays.fromMask(dto.repeatDays)
            val repeatRule = RepeatRuleCodec.decodeRule(dto.repeatRuleJson)
                ?: RepeatRule.fromLegacy(repeatDays)
            val dates = dto.dates(repeatRule.isRepeating)
                ?: invalidBackup("alarms[$index]: scheduled_date or pause is not a valid date range")
            alarms += BackupAlarm(
                time = TimeOfDay(dto.hour, dto.minute),
                label = dto.label,
                enabled = dto.enabled,
                repeatDays = RepeatRule.legacyMask(repeatRule),
                skipNextOccurrence = dto.skipNextOccurrence,
                ringtoneUri = dto.ringtoneUri?.takeIf { it.isNotBlank() },
                vibrate = dto.vibrate,
                // The same clamps the defaults pass through: an alarm's own
                // override is no freer than the setting it overrides.
                snoozeMinutes = dto.snoozeMinutes?.coerceIn(ClockLimits.SNOOZE_MINUTES),
                snoozeLimit = dto.snoozeLimit?.coerceIn(ClockLimits.SNOOZE_LIMIT),
                volumeRampSeconds = dto.volumeRampSeconds?.coerceIn(ClockLimits.VOLUME_RAMP_SECONDS),
                dismissChallenge = dto.dismissChallenge?.toEnum(DismissChallenge.NONE),
                deleteAfterUse = dto.deleteAfterUse,
                scheduledDate = dates.scheduledDate,
                pause = dates.pause,
                repeatRule = repeatRule,
                useGlobalRules = dto.useGlobalRules,
                disabledByGlobalRule = dto.disabledByGlobalRule?.takeIf(String::isNotBlank),
            )
        }

        val timers = mutableListOf<BackupTimer>()
        for ((index, dto) in this.timers.withIndex()) {
            if (dto.durationMillis < 0) {
                invalidBackup("timers[$index]: negative duration")
            }
            if (dto.label.length > MAX_LABEL_CHARS || (dto.ringtoneUri?.length ?: 0) > MAX_URI_CHARS) {
                tooLarge("timers[$index]: label or ringtone URI is too long")
            }
            timers += BackupTimer(
                label = dto.label,
                duration = dto.durationMillis.milliseconds.coerceIn(TimerPresets.MIN, TimerPresets.MAX),
                ringtoneUri = dto.ringtoneUri?.takeIf { it.isNotBlank() },
                sortOrder = dto.sortOrder,
                deleteAfterUse = dto.deleteAfterUse,
            )
        }

        val worldClocks = mutableListOf<BackupWorldClock>()
        for ((index, dto) in this.worldClocks.withIndex()) {
            if (!Zones.isValid(dto.zoneId)) {
                invalidBackup("worldClocks[$index]: not an IANA zone id: '${dto.zoneId}'")
            }
            if ((dto.label?.length ?: 0) > MAX_LABEL_CHARS) {
                tooLarge("worldClocks[$index]: label is too long")
            }
            worldClocks += BackupWorldClock(
                zoneId = dto.zoneId,
                label = dto.label?.takeIf { it.isNotBlank() },
                sortOrder = dto.sortOrder,
            )
        }

        val settingsDto = settings
        if ((settingsDto.alarmRingtoneUri?.length ?: 0) > MAX_URI_CHARS ||
            (settingsDto.timerRingtoneUri?.length ?: 0) > MAX_URI_CHARS ||
            (settingsDto.timerPresets?.size ?: 0) > 1_000
        ) {
            tooLarge("settings contain oversized values")
        }
        val settingsContent = BackupSettings(
            themeMode = settingsDto.themeMode.toEnum(ThemeMode.SYSTEM),
            dynamicColor = settingsDto.dynamicColor,
            defaults = ClockDefaults(
                snoozeMinutes = settingsDto.snoozeMinutes,
                snoozeLimit = settingsDto.snoozeLimit,
                vibrate = settingsDto.vibrate,
                volumeRampSeconds = settingsDto.volumeRampSeconds,
                alarmRingtoneUri = settingsDto.alarmRingtoneUri?.takeIf { it.isNotBlank() },
                timerRingtoneUri = settingsDto.timerRingtoneUri?.takeIf { it.isNotBlank() },
                timerVibrate = settingsDto.timerVibrate ?: settingsDto.vibrate,
                timerVolumeRampSeconds = settingsDto.timerVolumeRampSeconds,
                dismissChallenge = settingsDto.dismissChallenge.toEnum(DismissChallenge.NONE),
                homeZoneId = settingsDto.homeZoneId?.let(Zones::normalise),
                // Clamped on apply, by the preference, like every other default.
                alarmSilenceAfterMinutes = settingsDto.alarmSilenceAfterMinutes,
                timerSilenceAfterMinutes = settingsDto.timerSilenceAfterMinutes,
                volumeButtons = settingsDto.volumeButtons.toEnum(VolumeButtonAction.CONTROL_VOLUME),
                automaticLocalClock = settingsDto.automaticLocalClock,
            ),
            timerPresets = settingsDto.timerPresets?.map { it.milliseconds } ?: TimerPresets.BUILT_IN,
            worldClockSeconds = settingsDto.worldClockSeconds,
            compactHomeClock = settingsDto.compactHomeClock,
            quickTileDuration = parseQuickTimerDuration(settingsDto.quickTileDurationMillis),
            weekStart = WeekStartPref.parse(settingsDto.weekStart),
            bedtime = settingsDto.bedtime?.toBedtime(),
            density = settingsDto.density.toEnum(LayoutDensity.COMFORTABLE),
            actionStyle = settingsDto.actionStyle.toEnum(ActionStyle.ICONS),
            timerInput = settingsDto.timerInput.toEnum(TimerInput.KEYPAD),
            reduceMotion = settingsDto.reduceMotion,
            designStyle = settingsDto.designStyle.toEnum(DesignStyle.MIUIX),
            liquidGlass = settingsDto.liquidGlass,
            miuixDynamicColor = settingsDto.miuixDynamicColor,
            globalAlarmProgramJson = settingsDto.globalAlarmProgramJson?.takeIf { it.isNotBlank() },
            holidaySyncUrl = settingsDto.holidaySyncUrl?.takeIf { it.isNotBlank() },
            holidayAutoSync = settingsDto.holidayAutoSync,
            holidayOffKeywords = settingsDto.holidayOffKeywords,
            holidayWorkKeywords = settingsDto.holidayWorkKeywords,
        )

        val templates = repeatTemplates.mapNotNull { dto ->
            val root = RepeatRuleCodec.decodeCondition(dto.ruleJson) ?: return@mapNotNull null
            BackupRepeatTemplate(name = dto.name.trim(), root = root)
        }
        val overrides = holidayOverrides.mapNotNull { dto ->
            val date = parseDate(dto.date) ?: return@mapNotNull null
            val kind = HolidayKind.entries.firstOrNull { it.name == dto.kind } ?: return@mapNotNull null
            BackupHolidayOverride(date = date, kind = kind, name = dto.name.trim())
        }

        return BackupContent(
            exportedAt = Instant.fromEpochMilliseconds(exportedAtMillis),
            alarms = alarms,
            timers = timers,
            worldClocks = worldClocks,
            settings = settingsContent,
            repeatTemplates = templates,
            holidayOverrides = overrides,
        )
    }

    private class AlarmDatesContent(val scheduledDate: LocalDate?, val pause: PauseRange?)

    /**
     * Null when a date is present but malformed, out of [AlarmDates]' range, or
     * a pause has only one end or ends before it starts. Strict, like the
     * alarm's own hour and minute: a date is the alarm's meaning, not a
     * preference that can degrade to a default. Only the fields the alarm can
     * carry are read — a date belongs to a one-shot, a pause to a repeating
     * alarm, as the mapper reads them — so a leftover on the other kind is
     * dropped unread rather than able to reject the file.
     */
    private fun AlarmDto.dates(repeating: Boolean): AlarmDatesContent? {
        if (!repeating) {
            val scheduled = scheduledDate?.let { parseDate(it) ?: return null }
            return AlarmDatesContent(scheduled, null)
        }
        val startText = pauseStart
        val endText = pauseEnd
        if (startText == null && endText == null) return AlarmDatesContent(null, null)
        if (startText == null || endText == null) return null
        val start = parseDate(startText) ?: return null
        val end = parseDate(endText) ?: return null
        if (end.isBefore(start)) return null
        return AlarmDatesContent(null, PauseRange(start, end))
    }

    private fun parseDate(text: String): LocalDate? = try {
        LocalDate.parse(text).takeIf(AlarmDates::isValid)
    } catch (e: DateTimeParseException) {
        null
    }
}
