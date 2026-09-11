package de.jeanlucmakiola.clockula.data.stopwatch

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** The `stopwatch_laps` row; `lap_index` carries a unique index. */
@Entity(tableName = "stopwatch_laps", indices = [Index(value = ["lap_index"], unique = true)])
data class LapEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "lap_index") val lapIndex: Int,
    @ColumnInfo(name = "split_millis") val splitMillis: Long,
    @ColumnInfo(name = "cumulative_millis") val cumulativeMillis: Long,
)
