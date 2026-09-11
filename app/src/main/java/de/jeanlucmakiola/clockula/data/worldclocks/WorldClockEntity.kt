package de.jeanlucmakiola.clockula.data.worldclocks

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** The `world_clocks` row; `zone_id` carries a unique index. */
@Entity(
    tableName = "world_clocks",
    indices = [Index(value = ["zone_id"], unique = true), Index("sort_order")],
)
data class WorldClockEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    @ColumnInfo(name = "label") val label: String?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
)
