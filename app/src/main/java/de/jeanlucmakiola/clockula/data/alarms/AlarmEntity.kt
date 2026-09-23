package de.jeanlucmakiola.clockula.data.alarms

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The `alarms` row. Primitives only — every enum is stored as [Enum.name], every
 * instant as epoch millis and the repeat set as a 7-bit mask, so the whole
 * entity/domain translation lives in [AlarmMapper] where it can be tested.
 */
@Entity(tableName = "alarms", indices = [Index("enabled")])
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "hour") val hour: Int,
    @ColumnInfo(name = "minute") val minute: Int,
    @ColumnInfo(name = "label") val label: String,
    @ColumnInfo(name = "enabled") val enabled: Boolean,
    @ColumnInfo(name = "repeat_days") val repeatDays: Int,
    @ColumnInfo(name = "skip_next_occurrence") val skipNextOccurrence: Boolean,
    @ColumnInfo(name = "ringtone_uri") val ringtoneUri: String?,
    @ColumnInfo(name = "vibrate") val vibrate: Boolean?,
    @ColumnInfo(name = "snooze_minutes") val snoozeMinutes: Int?,
    @ColumnInfo(name = "snooze_limit") val snoozeLimit: Int?,
    @ColumnInfo(name = "volume_ramp_seconds") val volumeRampSeconds: Int?,
    @ColumnInfo(name = "dismiss_challenge") val dismissChallenge: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "delete_after_use", defaultValue = "0") val deleteAfterUse: Boolean = false,
)
