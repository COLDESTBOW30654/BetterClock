package de.jeanlucmakiola.clockula.data.backup

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `docs/BACKUP.md`'s top-level constants. */
const val BACKUP_FORMAT: String = "clockula-backup"
const val BACKUP_VERSION: Int = 2

/** The oldest version this build still reads. v1 is v2 without the alarm dates. */
const val BACKUP_MIN_VERSION: Int = 1

/** The wire shape of `clockula-backup-v1.json`. See `docs/BACKUP.md`. */
@Serializable
data class BackupDocument(
    val format: String,
    val version: Int,
    @SerialName("exportedAt") val exportedAtMillis: Long,
    val alarms: List<AlarmDto> = emptyList(),
    val timers: List<TimerDto> = emptyList(),
    val worldClocks: List<WorldClockDto> = emptyList(),
    val settings: SettingsDto,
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
    @SerialName("default_dismiss_challenge") val dismissChallenge: String = "NONE",
    @SerialName("home_zone_id") val homeZoneId: String? = null,
    /**
     * Absent is not empty: an empty list is a user who removed every preset,
     * while a file without the field (an older or hand-written one) keeps the
     * built-in ones.
     */
    @SerialName("timer_presets") val timerPresets: List<Long>? = null,
)
