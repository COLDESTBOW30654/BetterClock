package de.jeanlucmakiola.clockula.data.storage

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class StorageMigrationTest {

    @Test
    fun `before the first unlock nothing moves and storage waits`(@TempDir dir: Path) {
        val marker = dir.resolve("no_backup/marker").toFile()
        var moved = 0
        val migration = StorageMigration(marker, unlocked = { false }, moves = listOf({ moved++ }))

        assertThat(migration.prepare() to moved).isEqualTo(false to 0)
        assertThat(marker.exists()).isFalse()
    }

    @Test
    fun `the first unlocked run moves every store once`(@TempDir dir: Path) {
        val marker = dir.resolve("no_backup/marker").toFile()
        val moved = mutableListOf<String>()
        val migration = StorageMigration(
            marker,
            unlocked = { true },
            moves = listOf({ moved += "database" }, { moved += "prefs" }, { moved += "datastore" }),
        )

        assertThat(migration.prepare()).isTrue()
        assertThat(migration.prepare()).isTrue()
        assertThat(moved).containsExactly("database", "prefs", "datastore").inOrder()
        assertThat(marker.exists()).isTrue()
    }

    @Test
    fun `once moved, a locked start uses storage at once`(@TempDir dir: Path) {
        val marker = dir.resolve("marker").toFile().apply { createNewFile() }
        var moved = 0
        val migration = StorageMigration(marker, unlocked = { false }, moves = listOf({ moved++ }))

        assertThat(migration.prepare() to moved).isEqualTo(true to 0)
    }

    @Test
    fun `a failed move is reported, the others still run and it is not retried`(@TempDir dir: Path) {
        val marker = dir.resolve("marker").toFile()
        val failures = mutableListOf<Exception>()
        var later = 0
        val migration = StorageMigration(
            marker,
            unlocked = { true },
            moves = listOf({ error("disk said no") }, { later++ }),
            onMoveFailed = { failures += it },
        )

        assertThat(migration.prepare()).isTrue()
        assertThat(failures.single()).hasMessageThat().isEqualTo("disk said no")
        assertThat(later to marker.exists()).isEqualTo(1 to true)
    }

    @Test
    fun `a file moves with its contents and leaves no copy behind`(@TempDir dir: Path) {
        val source = dir.resolve("ce/files/datastore/prefs.pb").toFile().apply {
            parentFile.mkdirs()
            writeText("alarms")
        }
        val target = dir.resolve("de/files/datastore/prefs.pb").toFile()

        moveFile(source, target)

        assertThat(target.readText()).isEqualTo("alarms")
        assertThat(source.exists()).isFalse()
    }

    @Test
    fun `a file that was never written is nothing to move`(@TempDir dir: Path) {
        val target = dir.resolve("de/prefs.pb").toFile()

        moveFile(File(dir.toFile(), "missing"), target)

        assertThat(target.exists()).isFalse()
    }
}
