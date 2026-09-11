package de.jeanlucmakiola.clockula.data.worldclocks

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.FakeWorldClockDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * Adding a zone is idempotent and validating: `zone_id` is unique, and only an
 * IANA region id the device knows gets through.
 */
class WorldClockRepositoryTest {

    private val dao = FakeWorldClockDao()
    private val repository = WorldClockRepositoryImpl(dao)

    @Test
    fun `an empty store emits an empty list`() = runTest {
        assertThat(repository.worldClocks().first()).isEmpty()
    }

    @Test
    fun `adding a zone stores it at sort order zero`() = runTest {
        val id = repository.add("Europe/Berlin")

        val clocks = repository.worldClocks().first()
        assertThat(clocks).hasSize(1)
        assertThat(clocks.single().id).isEqualTo(id)
        assertThat(clocks.single().zoneId).isEqualTo("Europe/Berlin")
        assertThat(clocks.single().label).isNull()
        assertThat(clocks.single().sortOrder).isEqualTo(0)
    }

    @Test
    fun `adding the same zone twice returns the existing row`() = runTest {
        val first = repository.add("Europe/Berlin")

        val second = repository.add("Europe/Berlin")

        assertThat(second).isEqualTo(first)
        assertThat(repository.worldClocks().first()).hasSize(1)
    }

    @Test
    fun `a padded zone id is trimmed before storage`() = runTest {
        repository.add("  Europe/Berlin  ")

        assertThat(repository.worldClocks().first().single().zoneId).isEqualTo("Europe/Berlin")
    }

    @Test
    fun `a blank zone id is rejected and writes nothing`() = runTest {
        assertThrows<IllegalArgumentException> { repository.add("") }
        assertThrows<IllegalArgumentException> { repository.add("   ") }

        assertThat(repository.worldClocks().first()).isEmpty()
    }

    @Test
    fun `an unknown zone id is rejected and writes nothing`() = runTest {
        assertThrows<IllegalArgumentException> { repository.add("Mars/Phobos") }
        assertThrows<IllegalArgumentException> { repository.add("+02:00") }

        assertThat(repository.worldClocks().first()).isEmpty()
    }

    @Test
    fun `sort order continues from the highest existing`() = runTest {
        repository.add("Europe/Berlin")
        repository.add("America/New_York")

        val id = repository.add("Pacific/Auckland")

        assertThat(repository.worldClocks().first().single { it.id == id }.sortOrder).isEqualTo(2)
    }

    @Test
    fun `adding never hands back the insert sentinel`() = runTest {
        // A DAO whose insert always reports the unique-index conflict and whose
        // table stays empty — the row that won the race having been deleted.
        val hostile = object : FakeWorldClockDao() {
            override suspend fun insert(clock: WorldClockEntity): Long = -1L
        }

        assertThrows<IllegalStateException> { WorldClockRepositoryImpl(hostile).add("Europe/Berlin") }
    }

    @Test
    fun `a label is set, changed and cleared`() = runTest {
        val id = repository.add("Europe/Berlin")

        repository.setLabel(id, "Home")
        assertThat(repository.worldClocks().first().single().label).isEqualTo("Home")

        repository.setLabel(id, null)
        assertThat(repository.worldClocks().first().single().label).isNull()

        repository.setLabel(id, "   ")
        assertThat(repository.worldClocks().first().single().label).isNull()
    }

    @Test
    fun `removing re-emits the list without the clock`() = runTest {
        val first = repository.add("Europe/Berlin")
        val second = repository.add("America/New_York")

        repository.remove(first)

        assertThat(repository.worldClocks().first().map { it.id }).containsExactly(second)
    }

    @Test
    fun `reordering rewrites sort order and ignores an unknown id`() = runTest {
        val a = repository.add("Europe/Berlin")
        val b = repository.add("America/New_York")
        val c = repository.add("Pacific/Auckland")

        repository.reorder(listOf(c, 999L, a, b))

        val clocks = repository.worldClocks().first()
        assertThat(clocks.map { it.id }).containsExactly(c, a, b).inOrder()
        assertThat(clocks.map { it.sortOrder }).containsExactly(0, 1, 2).inOrder()
    }
}
