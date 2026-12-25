package de.jeanlucmakiola.clockula.data.holidays

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "holiday_entries",
    primaryKeys = ["epoch_day", "source"],
    indices = [Index("epoch_day"), Index("source")],
)
data class HolidayEntryEntity(
    @ColumnInfo(name = "epoch_day") val epochDay: Long,
    @ColumnInfo(name = "source") val source: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "calendar_id") val calendarId: Long?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

