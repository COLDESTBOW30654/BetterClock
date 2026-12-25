package de.jeanlucmakiola.clockula.data.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.data.alarms.AlarmDao
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateDao
import de.jeanlucmakiola.clockula.data.backup.BackupDao
import de.jeanlucmakiola.clockula.data.db.ClockulaDatabase
import de.jeanlucmakiola.clockula.data.db.Migrations
import de.jeanlucmakiola.clockula.data.holidays.HolidayDao
import de.jeanlucmakiola.clockula.data.repeat.RepeatTemplateDao
import de.jeanlucmakiola.clockula.data.stopwatch.LapDao
import de.jeanlucmakiola.clockula.data.storage.DeviceStorage
import de.jeanlucmakiola.clockula.data.storage.Store
import de.jeanlucmakiola.clockula.data.timers.TimerDao
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockDao
import javax.inject.Singleton

/**
 * The database and its five DAOs. No destructive-migration fallback: docs/PLAN.md
 * §12 wants every schema change to arrive with a tested migration, and a fallback
 * would quietly drop a user's alarms instead of failing loudly in review.
 *
 * In device-protected storage, so the alarms can be read before first unlock
 * (#37); `DeviceStorage` has moved any credential-encrypted copy there by now,
 * or kept the database where it was for this process if that move failed.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ClockulaDatabase =
        Room.databaseBuilder(
            DeviceStorage.storeContext(context, Store.DATABASE),
            ClockulaDatabase::class.java,
            DeviceStorage.databasePath(context),
        )
            .addMigrations(*Migrations.ALL)
            .build()

    @Provides
    fun provideAlarmDao(database: ClockulaDatabase): AlarmDao = database.alarmDao()

    @Provides
    fun provideAlarmStateDao(database: ClockulaDatabase): AlarmStateDao = database.alarmStateDao()

    @Provides
    fun provideTimerDao(database: ClockulaDatabase): TimerDao = database.timerDao()

    @Provides
    fun provideWorldClockDao(database: ClockulaDatabase): WorldClockDao = database.worldClockDao()

    @Provides
    fun provideLapDao(database: ClockulaDatabase): LapDao = database.lapDao()

    @Provides
    fun provideBackupDao(database: ClockulaDatabase): BackupDao = database.backupDao()

    @Provides
    fun provideHolidayDao(database: ClockulaDatabase): HolidayDao = database.holidayDao()

    @Provides
    fun provideRepeatTemplateDao(database: ClockulaDatabase): RepeatTemplateDao = database.repeatTemplateDao()
}
