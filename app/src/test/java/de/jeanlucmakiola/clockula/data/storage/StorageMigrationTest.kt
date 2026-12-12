package de.jeanlucmakiola.clockula.data.storage

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class StorageMigrationTest {

    /** A credential-encrypted copy as a file; moving it deletes it, as the real moves do. */
    private class FakeStore(dir: File, name: String, exists: Boolean, val fails: Boolean = false) {
        val source = File(dir, name).apply { if (exists) writeText(name) }
        var moves = 0
        val move = StoreMove(
            sourceExists = { source.exists() },
            move = {
                moves++
                if (fails) error("disk said no")
                source.delete()
            },
        )
    }

    private fun migration(
        marker: File,
        unlocked: Boolean,
        stores: Map<Store, FakeStore>,
        failures: MutableList<Store> = mutableListOf(),
    ) = StorageMigration(
        marker,
        unlocked = { unlocked },
        stores = stores.mapValues { it.value.move },
        onMoveFailed = { store, _ -> failures += store },
    )

    private fun allStores(dir: Path, exists: Boolean, failing: Store? = null) = Store.entries.associateWith {
        FakeStore(dir.toFile(), it.name, exists, fails = it == failing)
    }

    @Test
    fun `before the first unlock an unmoved install waits and nothing moves`(@TempDir dir: Path) {
        val marker = dir.resolve("no_backup/marker").toFile()
        val stores = allStores(dir, exists = true)

        assertThat(migration(marker, unlocked = false, stores).prepare()).isNull()
        assertThat(stores.values.sumOf { it.moves }).isEqualTo(0)
    }

    @Test
    fun `before the first unlock a moved install uses device-protected storage`(@TempDir dir: Path) {
        val marker = dir.resolve("marker").toFile().apply { createNewFile() }

        val decided = migration(marker, unlocked = false, allStores(dir, exists = false)).prepare()

        assertThat(decided).isEqualTo(Store.entries.associateWith { true })
    }

    @Test
    fun `the first unlocked start moves every store and marks it`(@TempDir dir: Path) {
        val marker = dir.resolve("no_backup/marker").toFile()
        val stores = allStores(dir, exists = true)

        val decided = migration(marker, unlocked = true, stores).prepare()

        assertThat(decided).isEqualTo(Store.entries.associateWith { true })
        assertThat(stores.values.map { it.moves }).containsExactly(1, 1, 1)
        assertThat(marker.exists()).isTrue()
    }

    @Test
    fun `a failed move keeps that store where it was, with its data, and retries next start`(@TempDir dir: Path) {
        val marker = dir.resolve("marker").toFile()
        val failures = mutableListOf<Store>()
        val stores = allStores(dir, exists = true, failing = Store.DATABASE)

        val decided = migration(marker, unlocked = true, stores, failures).prepare()!!

        assertThat(decided.getValue(Store.DATABASE)).isFalse()
        assertThat(decided.getValue(Store.DATASTORE) && decided.getValue(Store.UPCOMING_RECORD)).isTrue()
        assertThat(failures).containsExactly(Store.DATABASE)
        assertThat(stores.getValue(Store.DATABASE).source.exists()).isTrue()
        // Not marked: a locked start must not open the device-protected copy instead.
        assertThat(marker.exists()).isFalse()
        assertThat(migration(marker, unlocked = false, stores).prepare()).isNull()
    }

    @Test
    fun `a credential copy restored after the move is moved again and wins`(@TempDir dir: Path) {
        val marker = dir.resolve("marker").toFile().apply { createNewFile() }
        val stores = mapOf(Store.DATABASE to FakeStore(dir.toFile(), "db", exists = true))

        val decided = migration(marker, unlocked = true, stores).prepare()

        assertThat(decided).isEqualTo(mapOf(Store.DATABASE to true))
        assertThat(stores.getValue(Store.DATABASE).moves).isEqualTo(1)
    }

    @Test
    fun `a store with no credential copy is not touched`(@TempDir dir: Path) {
        val marker = dir.resolve("marker").toFile().apply { createNewFile() }
        val stores = allStores(dir, exists = false)

        migration(marker, unlocked = true, stores).prepare()

        assertThat(stores.values.sumOf { it.moves }).isEqualTo(0)
    }

    @Test
    fun `a file moves with its contents, replacing the old copy, and leaves no source`(@TempDir dir: Path) {
        val source = dir.resolve("ce/files/datastore/prefs.pb").toFile().apply {
            parentFile.mkdirs()
            writeText("restored")
        }
        val target = dir.resolve("de/files/datastore/prefs.pb").toFile().apply {
            parentFile.mkdirs()
            writeText("stale")
        }

        moveFile(source, target)

        assertThat(target.readText()).isEqualTo("restored")
        assertThat(source.exists()).isFalse()
    }

    @Test
    fun `a file that was never written is nothing to move`(@TempDir dir: Path) {
        val target = dir.resolve("de/prefs.pb").toFile()

        moveFile(File(dir.toFile(), "missing"), target)

        assertThat(target.exists()).isFalse()
    }
}
