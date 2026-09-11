package de.jeanlucmakiola.clockula.data.db

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Every migration this database has ever needed, in one place, so the list a
 * builder is handed is the list the tests assert on. The statements are copied
 * from the exported schema's `createSql` verbatim: `runMigrationsAndValidate`
 * compares the migrated database against that JSON column for column.
 */
object Migrations {
    /** v1 → v2: `CREATE TABLE alarm_states` — the snooze and ring state (M3). */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `alarm_states` (" +
                    "`alarm_id` INTEGER NOT NULL, " +
                    "`snoozed_until` INTEGER, " +
                    "`snooze_count` INTEGER NOT NULL, " +
                    "`ringing_since` INTEGER, " +
                    "`handled_occurrence` INTEGER, " +
                    "`skipped_occurrence` INTEGER, " +
                    "PRIMARY KEY(`alarm_id`), " +
                    "FOREIGN KEY(`alarm_id`) REFERENCES `alarms`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
