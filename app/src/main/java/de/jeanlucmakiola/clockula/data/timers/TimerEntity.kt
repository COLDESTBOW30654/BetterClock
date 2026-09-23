package de.jeanlucmakiola.clockula.data.timers

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** The `timers` row. Primitives only; all three anchors are millis. */
@Entity(tableName = "timers", indices = [Index("sort_order")])
data class TimerEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "label") val label: String,
    @ColumnInfo(name = "duration_millis") val durationMillis: Long,
    @ColumnInfo(name = "state") val state: String,
    @ColumnInfo(name = "remaining_millis") val remainingMillis: Long,
    @ColumnInfo(name = "started_at_elapsed_realtime_millis") val startedAtElapsedRealtimeMillis: Long?,
    @ColumnInfo(name = "ends_at_elapsed_realtime_millis") val endsAtElapsedRealtimeMillis: Long?,
    @ColumnInfo(name = "ends_at_wall_clock_millis") val endsAtWallClockMillis: Long?,
    @ColumnInfo(name = "ringtone_uri") val ringtoneUri: String?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "delete_after_use", defaultValue = "0") val deleteAfterUse: Boolean = false,
)
