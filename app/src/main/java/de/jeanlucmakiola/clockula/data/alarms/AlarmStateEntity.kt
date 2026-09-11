package de.jeanlucmakiola.clockula.data.alarms

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * The `alarm_states` row (schema v2): one row per alarm, volatile ring state
 * only. Cascades away with its alarm, so deleting an alarm takes its ring state
 * with it and M10's backup never sees it.
 */
@Entity(
    tableName = "alarm_states",
    foreignKeys = [
        ForeignKey(
            entity = AlarmEntity::class,
            parentColumns = ["id"],
            childColumns = ["alarm_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AlarmStateEntity(
    @PrimaryKey @ColumnInfo(name = "alarm_id") val alarmId: Long,
    @ColumnInfo(name = "snoozed_until") val snoozedUntil: Long?,
    @ColumnInfo(name = "snooze_count") val snoozeCount: Int,
    @ColumnInfo(name = "ringing_since") val ringingSince: Long?,
    @ColumnInfo(name = "handled_occurrence") val handledOccurrence: Long?,
    @ColumnInfo(name = "skipped_occurrence") val skippedOccurrence: Long?,
)
