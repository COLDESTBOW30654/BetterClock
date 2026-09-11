package de.jeanlucmakiola.clockula.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import de.jeanlucmakiola.clockula.data.alarms.AlarmDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmEntity
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateEntity
import de.jeanlucmakiola.clockula.data.stopwatch.LapDao
import de.jeanlucmakiola.clockula.data.stopwatch.LapEntity
import de.jeanlucmakiola.clockula.data.timers.TimerDao
import de.jeanlucmakiola.clockula.data.timers.TimerEntity
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockDao
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockEntity

/**
 * Clockula's own storage. Version 2; the schema is exported to `app/schemas/`
 * and committed, so every later migration is reviewable and testable.
 *
 * No `TypeConverters` — every column is a primitive and the whole translation
 * lives in the mappers — and no destructive-migration fallback: a schema change
 * that arrived without a migration would otherwise eat the user's alarms.
 */
@Database(
    entities = [
        AlarmEntity::class,
        AlarmStateEntity::class,
        TimerEntity::class,
        WorldClockEntity::class,
        LapEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class ClockulaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun alarmStateDao(): AlarmStateDao
    abstract fun timerDao(): TimerDao
    abstract fun worldClockDao(): WorldClockDao
    abstract fun lapDao(): LapDao

    companion object {
        const val NAME: String = "clockula.db"
    }
}
