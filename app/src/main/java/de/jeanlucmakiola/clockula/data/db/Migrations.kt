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

    /** v2 → v3: `delete_after_use` on `alarms` and on `timers` (M9 D10). */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(connection: SQLiteConnection) {
            // `DEFAULT 0` matches the entities' own `defaultValue`, so the
            // migrated table validates against the exported schema — and every
            // row written before M9 reads as the permanent alarm it was.
            connection.execSQL(
                "ALTER TABLE `alarms` ADD COLUMN `delete_after_use` INTEGER NOT NULL DEFAULT 0",
            )
            connection.execSQL(
                "ALTER TABLE `timers` ADD COLUMN `delete_after_use` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    /** v3 → v4: `scheduled_date`, `pause_start` and `pause_end` on `alarms` (#21). */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(connection: SQLiteConnection) {
            // Nullable with no default, as the entity declares them: every alarm
            // written before v4 reads as unscheduled and unpaused.
            connection.execSQL("ALTER TABLE `alarms` ADD COLUMN `scheduled_date` INTEGER")
            connection.execSQL("ALTER TABLE `alarms` ADD COLUMN `pause_start` INTEGER")
            connection.execSQL("ALTER TABLE `alarms` ADD COLUMN `pause_end` INTEGER")
        }
    }

    /** v4 → v5: `repeat_rule_json` on `alarms`, plus `holiday_entries` and `repeat_templates`. */
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `alarms` ADD COLUMN `repeat_rule_json` TEXT")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `holiday_entries` (" +
                    "`epoch_day` INTEGER NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`kind` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`calendar_id` INTEGER, " +
                    "`updated_at` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`epoch_day`, `source`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_holiday_entries_epoch_day` ON `holiday_entries` (`epoch_day`)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_holiday_entries_source` ON `holiday_entries` (`source`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `repeat_templates` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`rule_json` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
        }
    }

    /** v5 → v6: `use_global_rules` and `disabled_by_global_rule` on `alarms`. */
    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `alarms` ADD COLUMN `use_global_rules` INTEGER NOT NULL DEFAULT 1",
            )
            connection.execSQL(
                "ALTER TABLE `alarms` ADD COLUMN `disabled_by_global_rule` TEXT",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
}
