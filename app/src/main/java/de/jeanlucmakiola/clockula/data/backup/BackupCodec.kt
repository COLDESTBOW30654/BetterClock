package de.jeanlucmakiola.clockula.data.backup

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
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.backup.BackupTimer
import de.jeanlucmakiola.clockula.domain.backup.BackupWorldClock
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeEffects
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeLimits
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverSettings
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration
import de.jeanlucmakiola.floret.prefs.ThemeMode
import de.jeanlucmakiola.floret.prefs.toEnum
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * Why a restore failed, in words a user can act on. The codec's own four, plus
 * the two the caller meets around it: the file would not open, or the import
 * itself failed after the file was valid.
 */
enum class BackupProblem { NOT_A_BACKUP, NEWER_VERSION, INVALID_DATA, TOO_LARGE, UNREADABLE, NOT_APPLIED }

/**
 * The result of [BackupCodec.decode]: either a validated [BackupContent], or
 * why not — [problem] for the user, [reason] the specific detail, in English,
 * for tests and logs.
 */
sealed interface BackupResult {
    data class Success(val content: BackupContent) : BackupResult
    data class Failure(val problem: BackupProblem, val reason: String) : BackupResult
}

/**
 * The JSON wire format ↔ [BackupContent]. Pure Kotlin — no Android import —
 * so the round trip and every rejection path are JVM-unit-testable.
 * See `docs/BACKUP.md` for the schema this implements, including exactly
 * which fields are tolerant of being unknown/malformed and which reject the
 * whole file.
 */
object BackupCodec {

    private const val MAX_DOCUMENT_CHARS = 8 * 1024 * 1024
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
        json.encodeToString(BackupDocument.serializer(), content.toDocument())

    fun decode(text: String): BackupResult {
        if (text.length > MAX_DOCUMENT_CHARS) {
            return BackupResult.Failure(BackupProblem.TOO_LARGE, "backup exceeds the 8 MiB limit")
        }
        val document = try {
            json.decodeFromString(BackupDocument.serializer(), text)
        } catch (e: SerializationException) {
            return BackupResult.Failure(BackupProblem.NOT_A_BACKUP, "not a valid backup file: ${e.message}")
        } catch (e: IllegalArgumentException) {
            return BackupResult.Failure(BackupProblem.NOT_A_BACKUP, "not a valid backup file: ${e.message}")
        }
        return document.toContent()
    }

    // --- encode ---

    private fun BackupContent.toDocument(): BackupDocument = BackupDocument(
        format = BACKUP_FORMAT,
        version = BACKUP_VERSION,
        exportedAtMillis = exportedAt.toEpochMilliseconds(),
        alarms = alarms.map { it.toDto() },
        timers = timers.map { it.toDto() },
        worldClocks = worldClocks.map { it.toDto() },
        settings = settings.toDto(),
    )

    private fun BackupAlarm.toDto() = AlarmDto(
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
        deleteAfterUse = deleteAfterUse,
        scheduledDate = scheduledDate?.toString(),
        pauseStart = pause?.start?.toString(),
        pauseEnd = pause?.end?.toString(),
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
        screenSaverStyle = screenSaver.style.name,
        screenSaverNightMode = screenSaver.nightMode,
        quickTileDurationMillis = quickTileDuration.inWholeMilliseconds,
        weekStart = weekStart.storageValue,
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

    private fun BackupDocument.toContent(): BackupResult {
        if (format != BACKUP_FORMAT) {
            return BackupResult.Failure(BackupProblem.NOT_A_BACKUP, "unknown format: '$format'")
        }
        if (version !in BACKUP_MIN_VERSION..BACKUP_VERSION) {
            val problem = if (version > BACKUP_VERSION) BackupProblem.NEWER_VERSION else BackupProblem.INVALID_DATA
            return BackupResult.Failure(problem, "unsupported backup version: $version")
        }
        if (alarms.size > MAX_ALARMS || timers.size > MAX_TIMERS || worldClocks.size > MAX_WORLD_CLOCKS) {
            return BackupResult.Failure(BackupProblem.TOO_LARGE, "backup contains too many records")
        }

        val alarms = mutableListOf<BackupAlarm>()
        for ((index, dto) in this.alarms.withIndex()) {
            if (dto.hour !in 0..23 || dto.minute !in 0..59) {
                return BackupResult.Failure(
                    BackupProblem.INVALID_DATA,
                    "alarms[$index]: hour/minute out of range (${dto.hour}:${dto.minute})",
                )
            }
            if (dto.label.length > MAX_LABEL_CHARS || (dto.ringtoneUri?.length ?: 0) > MAX_URI_CHARS) {
                return BackupResult.Failure(
                    BackupProblem.TOO_LARGE,
                    "alarms[$index]: label or ringtone URI is too long",
                )
            }
            val repeatDays = RepeatDays.fromMask(dto.repeatDays)
            val dates = dto.dates(repeatDays.isRepeating)
                ?: return BackupResult.Failure(
                    BackupProblem.INVALID_DATA,
                    "alarms[$index]: scheduled_date or pause is not a valid date range",
                )
            alarms += BackupAlarm(
                time = TimeOfDay(dto.hour, dto.minute),
                label = dto.label,
                enabled = dto.enabled,
                repeatDays = repeatDays,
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
            )
        }

        val timers = mutableListOf<BackupTimer>()
        for ((index, dto) in this.timers.withIndex()) {
            if (dto.durationMillis < 0) {
                return BackupResult.Failure(BackupProblem.INVALID_DATA, "timers[$index]: negative duration")
            }
            if (dto.label.length > MAX_LABEL_CHARS || (dto.ringtoneUri?.length ?: 0) > MAX_URI_CHARS) {
                return BackupResult.Failure(
                    BackupProblem.TOO_LARGE,
                    "timers[$index]: label or ringtone URI is too long",
                )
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
                return BackupResult.Failure(
                    BackupProblem.INVALID_DATA,
                    "worldClocks[$index]: not an IANA zone id: '${dto.zoneId}'",
                )
            }
            if ((dto.label?.length ?: 0) > MAX_LABEL_CHARS) {
                return BackupResult.Failure(BackupProblem.TOO_LARGE, "worldClocks[$index]: label is too long")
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
            return BackupResult.Failure(BackupProblem.TOO_LARGE, "settings contain oversized values")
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
            screenSaver = ScreenSaverSettings(
                style = settingsDto.screenSaverStyle.toEnum(ScreenSaverStyle.DIGITAL),
                nightMode = settingsDto.screenSaverNightMode,
            ),
            quickTileDuration = parseQuickTimerDuration(settingsDto.quickTileDurationMillis),
            weekStart = WeekStartPref.parse(settingsDto.weekStart),
            bedtime = settingsDto.bedtime?.toBedtime(),
        )

        return BackupResult.Success(
            BackupContent(
                exportedAt = Instant.fromEpochMilliseconds(exportedAtMillis),
                alarms = alarms,
                timers = timers,
                worldClocks = worldClocks,
                settings = settingsContent,
            ),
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
