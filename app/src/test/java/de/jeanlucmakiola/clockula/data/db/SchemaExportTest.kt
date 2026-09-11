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
}
