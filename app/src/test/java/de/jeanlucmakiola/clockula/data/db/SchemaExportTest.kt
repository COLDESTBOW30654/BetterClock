package de.jeanlucmakiola.clockula.data.db

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The exported schema is the contract a migration is reviewed against. If it is
 * not committed, docs/PLAN.md §12's "migrations tested from v1" has nothing to
 * test against.
 */
class SchemaExportTest {

    private val schemasDir: File =
        listOf(File("schemas"), File("app/schemas")).firstOrNull { it.isDirectory } ?: File("app/schemas")

    @Test
    fun `the version 1 schema is exported and committed`() {
        val schema = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase/1.json")

        assertThat(schema.isFile).isTrue()
        val text = schema.readText()
        assertThat(text).isNotEmpty()
        assertThat(text).contains("\"version\": 1")
        assertThat(text).contains("\"tableName\": \"alarms\"")
        assertThat(text).contains("\"tableName\": \"timers\"")
        assertThat(text).contains("\"tableName\": \"world_clocks\"")
        assertThat(text).contains("\"tableName\": \"stopwatch_laps\"")
    }

    @Test
    fun `the version 2 schema is exported and committed`() {
        val schema = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase/2.json")

        assertThat(schema.isFile).isTrue()
        val text = schema.readText()
        assertThat(text).isNotEmpty()
        assertThat(text).contains("\"version\": 2")
        assertThat(text).contains("\"tableName\": \"alarm_states\"")
    }

    @Test
    fun `the version 3 schema is exported and committed`() {
        val schema = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase/3.json")

        assertThat(schema.isFile).isTrue()
        val text = schema.readText()
        assertThat(text).contains("\"version\": 3")
        assertThat(text).contains("delete_after_use")
        assertThat(text).contains("\"tableName\": \"alarms\"")
        assertThat(text).contains("\"tableName\": \"timers\"")
    }

    @Test
    fun `the version 4 schema is exported and committed`() {
        val schema = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase/4.json")

        assertThat(schema.isFile).isTrue()
        val text = schema.readText()
        assertThat(text).contains("\"version\": 4")
        assertThat(text).contains("scheduled_date")
        assertThat(text).contains("pause_start")
        assertThat(text).contains("pause_end")
    }

    @Test
    fun `the version 5 schema is exported and committed`() {
        val schema = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase/5.json")

        assertThat(schema.isFile).isTrue()
        val text = schema.readText()
        assertThat(text).contains("\"version\": 5")
        assertThat(text).contains("repeat_rule_json")
        assertThat(text).contains("\"tableName\": \"holiday_entries\"")
        assertThat(text).contains("\"tableName\": \"repeat_templates\"")
    }

    @Test
    fun `the version 6 schema is exported and committed`() {
        val schema = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase/6.json")

        assertThat(schema.isFile).isTrue()
        val text = schema.readText()
        assertThat(text).contains("\"version\": 6")
        assertThat(text).contains("use_global_rules")
        assertThat(text).contains("disabled_by_global_rule")
    }

    @Test
    fun `the previous version is never regenerated away`() {
        val schemas = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase")

        assertThat(schemas.list()?.toList()).containsAtLeast("1.json", "2.json", "3.json", "4.json", "5.json", "6.json")
    }

    @Test
    fun `the migrations form an unbroken chain up to the exported schema version`() {
        val exported = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase")
            .list()!!.map { it.removeSuffix(".json").toInt() }
        val migrations = Migrations.ALL.toList()

        assertThat(exported.max()).isEqualTo(6)
        assertThat(migrations).hasSize(5)
        assertThat(migrations.map { it.startVersion to it.endVersion })
            .containsExactly(1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6).inOrder()
        assertThat(migrations)
            .containsExactly(
                Migrations.MIGRATION_1_2,
                Migrations.MIGRATION_2_3,
                Migrations.MIGRATION_3_4,
                Migrations.MIGRATION_4_5,
                Migrations.MIGRATION_5_6,
            )
            .inOrder()
    }
}
