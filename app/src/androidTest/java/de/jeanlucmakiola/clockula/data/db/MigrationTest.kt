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
 * The only proof the v1 → v2 migration works. A migration that fails eats the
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
