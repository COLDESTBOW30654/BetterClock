package de.jeanlucmakiola.clockula.data.backup

import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDefaults
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `docs/BACKUP.md`'s top-level constants. */
const val BACKUP_FORMAT: String = "betterclock-backup"
const val BACKUP_VERSION: Int = 4

/** The oldest version this build still reads. v1 is v2 without the alarm dates. */
const val BACKUP_MIN_VERSION: Int = 1

/** The largest backup Clockula reads or writes, in bytes (and, decoded, in characters). */
const val BACKUP_MAX_BYTES: Int = 8 * 1024 * 1024

/**
 * The wire shape of `betterclock-backup-v1.json`. `format`, `version` and
 * `exportedAt` are floret core-backup's envelope keys; `format` and
 * `version` are checked by its rules. See `docs/BACKUP.md`.
 */
@Serializable
data class BackupFile(
    val format: String,
    val version: Int,
    @SerialName("exportedAt") val exportedAtMillis: Long,
    val alarms: List<AlarmDto> = emptyList(),
    val timers: List<TimerDto> = emptyList(),
    val worldClocks: List<WorldClockDto> = emptyList(),
    val settings: SettingsDto,
    @SerialName("repeat_templates") val repeatTemplates: List<RepeatTemplateDto> = emptyList(),
    @SerialName("holiday_overrides") val holidayOverrides: List<HolidayOverrideDto> = emptyList(),
)

@Serializable
data class RepeatTemplateDto(
    val name: String,
    @SerialName("rule_json") val ruleJson: String,
)

@Serializable
data class HolidayOverrideDto(
    val date: String,
    val kind: String,
    val name: String = "",
)

/** Config only — never the `alarm_states` ring-state table. Field names mirror the `alarms` columns. */
@Serializable
data class AlarmDto(
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val enabled: Boolean = true,
    @SerialName("repeat_days") val repeatDays: Int = 0,
    @SerialName("skip_next_occurrence") val skipNextOccurrence: Boolean = false,
    @SerialName("ringtone_uri") val ringtoneUri: String? = null,
    val vibrate: Boolean? = null,
    @SerialName("snooze_minutes") val snoozeMinutes: Int? = null,
    @SerialName("snooze_limit") val snoozeLimit: Int? = null,
    @SerialName("volume_ramp_seconds") val volumeRampSeconds: Int? = null,
    @SerialName("dismiss_challenge") val dismissChallenge: String? = null,
    @SerialName("delete_after_use") val deleteAfterUse: Boolean = false,
    /** v2: ISO-8601 local dates (`2026-10-28`). */
    @SerialName("scheduled_date") val scheduledDate: String? = null,
    @SerialName("pause_start") val pauseStart: String? = null,
    @SerialName("pause_end") val pauseEnd: String? = null,
    /** v3: JSON-encoded `RepeatRule` for SmartWorkday, SmartRestDay and Scratch custom rules. */
    @SerialName("repeat_rule_json") val repeatRuleJson: String? = null,
    /** v4: whether global advanced alarm rules apply, and optional rule name that disabled this alarm. */
    @SerialName("use_global_rules") val useGlobalRules: Boolean = true,
    @SerialName("disabled_by_global_rule") val disabledByGlobalRule: String? = null,
)

/** Config only — never state, the running anchors, or `ends_at_wall_clock`. */
@Serializable
data class TimerDto(
    val label: String = "",
    @SerialName("duration_millis") val durationMillis: Long,
    @SerialName("ringtone_uri") val ringtoneUri: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("delete_after_use") val deleteAfterUse: Boolean = false,
)

@Serializable
data class WorldClockDto(
    @SerialName("zone_id") val zoneId: String,
    val label: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

/**
 * Field names mirror `ClockPrefs`'/`SettingsPrefs`' on-disk keys. Older files
 * may still carry `default_timer_duration_millis`, a setting that no longer
 * exists; the codec ignores unknown keys, so they still import.
 */
@Serializable
data class SettingsDto(
    @SerialName("theme_mode") val themeMode: String = "SYSTEM",
    @SerialName("dynamic_color") val dynamicColor: Boolean = true,
    @SerialName("default_snooze_minutes") val snoozeMinutes: Int = 10,
    @SerialName("default_snooze_limit") val snoozeLimit: Int = 3,
    @SerialName("default_vibrate") val vibrate: Boolean = true,
    @SerialName("default_volume_ramp_seconds") val volumeRampSeconds: Int = 15,
    @SerialName("default_alarm_ringtone_uri") val alarmRingtoneUri: String? = null,
    @SerialName("default_timer_ringtone_uri") val timerRingtoneUri: String? = null,
    /**
     * Absent in a file from before timers had their own vibration; such a file
     * restores [vibrate] here, which is what its timers vibrated by.
     */
    @SerialName("default_timer_vibrate") val timerVibrate: Boolean? = null,
    @SerialName("default_timer_volume_ramp_seconds") val timerVolumeRampSeconds: Int = 0,
    @SerialName("default_dismiss_challenge") val dismissChallenge: String = "NONE",
    @SerialName("home_zone_id") val homeZoneId: String? = null,
    @SerialName("volume_buttons_while_ringing") val volumeButtons: String = "CONTROL_VOLUME",
    /**
     * Minutes, or 0 for "Never". Absent in a file from before the setting
     * existed, which is v1's fixed ten minutes.
     */
    @SerialName("default_alarm_silence_after_minutes") val alarmSilenceAfterMinutes: Int = SilenceAfter.DEFAULT_MINUTES,
    @SerialName("default_timer_silence_after_minutes") val timerSilenceAfterMinutes: Int = SilenceAfter.DEFAULT_MINUTES,
    /** Absent in files from before #24, which keeps the default: on. */
    @SerialName("automatic_local_clock") val automaticLocalClock: Boolean = true,
    /** Absent in files from before it existed, which keeps the default: off. */
    @SerialName("world_clock_show_seconds") val worldClockSeconds: Boolean = false,
    /** Absent in files from before #29, which keeps the default: off. */
    @SerialName("world_clock_compact_home") val compactHomeClock: Boolean = false,
    /**
     * Absent is not empty: an empty list is a user who removed every preset,
     * while a file without the field (an older or hand-written one) keeps the
     * built-in ones.
     */
    @SerialName("timer_presets") val timerPresets: List<Long>? = null,
    /** Absent from files written before issue #1; restoring one keeps the current bedtime settings. */
    val bedtime: BedtimeDto? = null,
    /** Absent (a file from before #26) or out of range keeps the tile's default. */
    @SerialName("quick_tile_duration_millis") val quickTileDurationMillis: Long? = null,
    /** Absent (a file from before #30), null or unrecognised follows the locale, the default. */
    @SerialName("week_start") val weekStart: String? = null,
    /** The shared appearance choices; absent in older files, unknown values, restore the defaults. */
    @SerialName("layout_density") val density: String = "COMFORTABLE",
    @SerialName("action_style") val actionStyle: String = "ICONS",
    @SerialName("timer_input") val timerInput: String = "KEYPAD",
    @SerialName("reduce_motion") val reduceMotion: Boolean = false,
    @SerialName("design_style") val designStyle: String = "MIUIX",
    @SerialName("liquid_glass") val liquidGlass: Boolean = false,
    @SerialName("miuix_dynamic_color") val miuixDynamicColor: Boolean = false,
    @SerialName("global_alarm_program_json") val globalAlarmProgramJson: String? = null,
    @SerialName("holiday_sync_url") val holidaySyncUrl: String? = null,
    @SerialName("holiday_auto_sync") val holidayAutoSync: Boolean = false,
    @SerialName("holiday_off_keywords") val holidayOffKeywords: String = HolidayDefaults.DEFAULT_OFF_KEYWORDS,
    @SerialName("holiday_work_keywords") val holidayWorkKeywords: String = HolidayDefaults.DEFAULT_WORK_KEYWORDS,
)

/**
 * The bedtime schedule (issue #1). Times are minutes since midnight, like the
 * `BedtimePrefs` keys; `days` is the same 7-bit mask an alarm's `repeat_days` is.
 */
@Serializable
data class BedtimeDto(
    val enabled: Boolean = DEFAULT_BEDTIME.enabled,
    @SerialName("bedtime_minutes") val bedtimeMinutes: Int = DEFAULT_BEDTIME.bedtime.minutesOfDay,
    @SerialName("wake_minutes") val wakeMinutes: Int = DEFAULT_BEDTIME.wakeTime.minutesOfDay,
    val days: Int = DEFAULT_BEDTIME.days.mask,
    @SerialName("reminder_minutes") val reminderMinutes: Int = DEFAULT_BEDTIME.reminderMinutes,
    val grayscale: Boolean = DEFAULT_BEDTIME.effects.grayscale,
    @SerialName("dim_wallpaper") val dimWallpaper: Boolean = DEFAULT_BEDTIME.effects.dimWallpaper,
    @SerialName("dark_theme") val darkTheme: Boolean = DEFAULT_BEDTIME.effects.darkTheme,
    @SerialName("hide_always_on_display") val hideAlwaysOnDisplay: Boolean = DEFAULT_BEDTIME.effects.hideAlwaysOnDisplay,
)

/** A missing field restores what a fresh install has. */
private val DEFAULT_BEDTIME = BedtimeSettings()
