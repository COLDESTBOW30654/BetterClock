package de.jeanlucmakiola.clockula.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import de.jeanlucmakiola.clockula.data.alarms.AlarmDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmEntity
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateEntity
import de.jeanlucmakiola.clockula.data.backup.BackupDao
import de.jeanlucmakiola.clockula.data.holidays.HolidayDao
import de.jeanlucmakiola.clockula.data.holidays.HolidayEntryEntity
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateDao
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateEntity
import de.jeanlucmakiola.clockula.data.stopwatch.LapDao
import de.jeanlucmakiola.clockula.data.stopwatch.LapEntity
import de.jeanlucmakiola.clockula.data.timers.TimerDao
import de.jeanlucmakiola.clockula.data.timers.TimerEntity
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockDao
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockEntity

/**
 * Clockula's own storage. Version 6; the schema is exported to `app/schemas/`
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
        HolidayEntryEntity::class,
        RepeatTemplateEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class ClockulaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun alarmStateDao(): AlarmStateDao
    abstract fun timerDao(): TimerDao
    abstract fun worldClockDao(): WorldClockDao
    abstract fun lapDao(): LapDao
    /** M10's backup import: no schema change, only new queries over existing tables. */
    abstract fun backupDao(): BackupDao
    abstract fun holidayDao(): HolidayDao
    abstract fun repeatTemplateDao(): RepeatTemplateDao

    companion object {
        const val NAME: String = "clockula.db"
    }
}
