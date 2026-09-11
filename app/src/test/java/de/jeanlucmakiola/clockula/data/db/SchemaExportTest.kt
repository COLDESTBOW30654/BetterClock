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
    fun `the previous version is never regenerated away`() {
        val schemas = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase")

        assertThat(schemas.list()?.toList()).containsAtLeast("1.json", "2.json")
    }

    @Test
    fun `exactly one migration ships, and it reaches the exported schema version`() {
        val exported = File(schemasDir, "de.jeanlucmakiola.clockula.data.db.ClockulaDatabase")
            .list()!!.map { it.removeSuffix(".json").toInt() }

        assertThat(exported.max()).isEqualTo(2)
        assertThat(Migrations.ALL.toList()).hasSize(1)
        assertThat(Migrations.ALL.single().startVersion).isEqualTo(1)
        assertThat(Migrations.ALL.single().endVersion).isEqualTo(2)
        assertThat(Migrations.ALL.single()).isEqualTo(Migrations.MIGRATION_1_2)
    }
}
