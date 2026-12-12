package de.jeanlucmakiola.clockula.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateEntity
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The only proof the migrations work. A migration that fails eats the
 * user's alarms, so it is validated against the exported schema rather than
 * eyeballed. Device only; the build gate compiles it.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ClockulaDatabase::class.java,
    )

    private val insertAlarm = """
        INSERT INTO alarms (
            id, hour, minute, label, enabled, repeat_days, skip_next_occurrence, ringtone_uri,
            vibrate, snooze_minutes, snooze_limit, volume_ramp_seconds, dismiss_challenge,
            created_at, updated_at
        ) VALUES (1, 7, 5, 'Gym', 1, 31, 0, 'content://media/42', 0, 7, 2, 30, 'MATH',
            1700000000000, 1700000060000)
    """.trimIndent()

    private val insertTimer = """
        INSERT INTO timers (
            id, label, duration_millis, state, remaining_millis,
            started_at_elapsed_realtime_millis, ends_at_elapsed_realtime_millis,
            ends_at_wall_clock_millis, ringtone_uri, sort_order, created_at, updated_at
        ) VALUES (1, 'Pasta', 300000, 'IDLE', 300000, NULL, NULL, NULL, NULL, 0,
            1700000000000, 1700000060000)
    """.trimIndent()

    private fun migratedDatabase(): ClockulaDatabase {
        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ClockulaDatabase::class.java,
            DB_NAME,
        ).addMigrations(*Migrations.ALL).build()
        helper.closeWhenFinished(db)
        return db
    }

    @Test
    fun theMigrationValidatesAgainstTheExportedVersionTwoSchema() {
        helper.createDatabase(DB_NAME, 1).close()

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 2, true, Migrations.MIGRATION_1_2)

        assertThat(migrated.version).isEqualTo(2)
        migrated.close()
    }

    @Test
    fun alarmsWrittenAtVersionOneSurviveTheMigrationUnchanged() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL(insertAlarm)
            close()
        }

        helper.runMigrationsAndValidate(DB_NAME, 2, true, Migrations.MIGRATION_1_2).close()

        val alarm = runBlocking { migratedDatabase().alarmDao().findById(1L) }
        assertThat(alarm).isNotNull()
        assertThat(alarm!!.label).isEqualTo("Gym")
        assertThat(alarm.hour).isEqualTo(7)
        assertThat(alarm.repeatDays).isEqualTo(31)
    }

    @Test
    fun ringStateIsAcceptedForAnExistingAlarmAndRefusedForOneThatIsNotThere() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL(insertAlarm)
            close()
        }
        helper.runMigrationsAndValidate(DB_NAME, 2, true, Migrations.MIGRATION_1_2).close()
        val db = migratedDatabase()

        runBlocking { db.alarmStateDao().upsert(ringStateFor(alarmId = 1L)) }

        assertThat(runBlocking { db.alarmStateDao().findByAlarmId(1L) }).isNotNull()
        runCatching { runBlocking { db.alarmStateDao().upsert(ringStateFor(alarmId = 404L)) } }
            .also { assertThat(it.isFailure).isTrue() }
    }

    @Test
    fun deletingAnAlarmCascadesItsRingStateAway() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL(insertAlarm)
            close()
        }
        helper.runMigrationsAndValidate(DB_NAME, 2, true, Migrations.MIGRATION_1_2).close()
        val db = migratedDatabase()
        runBlocking { db.alarmStateDao().upsert(ringStateFor(alarmId = 1L)) }

        runBlocking { db.alarmDao().deleteById(1L) }

        assertThat(runBlocking { db.alarmStateDao().findByAlarmId(1L) }).isNull()
    }

    @Test
    fun theSecondMigrationValidatesAgainstTheExportedVersionThreeSchema() {
        helper.createDatabase(DB_NAME, 2).close()

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 3, true, Migrations.MIGRATION_2_3)

        assertThat(migrated.version).isEqualTo(3)
        migrated.close()
    }

    @Test
    fun rowsWrittenAtVersionTwoSurviveAsPermanentOnes() {
        helper.createDatabase(DB_NAME, 2).apply {
            execSQL(insertAlarm)
            execSQL(insertTimer)
            close()
        }

        helper.runMigrationsAndValidate(DB_NAME, 3, true, Migrations.MIGRATION_2_3).close()

        val db = migratedDatabase()
        val alarm = runBlocking { db.alarmDao().findById(1L) }
        val timer = runBlocking { db.timerDao().findById(1L) }
        assertThat(alarm!!.deleteAfterUse).isFalse()
        assertThat(timer!!.deleteAfterUse).isFalse()
    }

    @Test
    fun theThirdMigrationValidatesAgainstTheExportedVersionFourSchema() {
        helper.createDatabase(DB_NAME, 3).close()

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 4, true, Migrations.MIGRATION_3_4)

        assertThat(migrated.version).isEqualTo(4)
        migrated.close()
    }

    @Test
    fun alarmsWrittenAtVersionThreeSurviveUnscheduledAndUnpaused() {
        helper.createDatabase(DB_NAME, 3).apply {
            execSQL(insertAlarm)
            close()
        }

        helper.runMigrationsAndValidate(DB_NAME, 4, true, Migrations.MIGRATION_3_4).close()

        val alarm = runBlocking { migratedDatabase().alarmDao().findById(1L) }
        assertThat(alarm!!.label).isEqualTo("Gym")
        assertThat(alarm.repeatDays).isEqualTo(31)
        assertThat(alarm.scheduledDate).isNull()
        assertThat(alarm.pauseStart).isNull()
        assertThat(alarm.pauseEnd).isNull()
    }

    @Test
    fun aDatabaseFromVersionOneMigratesAllTheWayToTheCurrentSchema() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL(insertAlarm)
            close()
        }

        helper.runMigrationsAndValidate(DB_NAME, 4, true, *Migrations.ALL).close()

        val alarm = runBlocking { migratedDatabase().alarmDao().findById(1L) }
        assertThat(alarm!!.deleteAfterUse).isFalse()
        assertThat(alarm.scheduledDate).isNull()
    }

    private fun ringStateFor(alarmId: Long) = AlarmStateEntity(
        alarmId = alarmId,
        snoozedUntil = 1_700_000_100_000L,
        snoozeCount = 1,
        ringingSince = 1_700_000_200_000L,
        handledOccurrence = 1_700_000_300_000L,
        skippedOccurrence = null,
    )

    private companion object {
        const val DB_NAME = "clockula-migration-test.db"
    }
}
