package de.jeanlucmakiola.clockula.ui.worldclock

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockEntity
import de.jeanlucmakiola.clockula.domain.worldclock.WorldClocks
import de.jeanlucmakiola.clockula.testing.FakeWorldClockDao
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.WorldClockHarness
import de.jeanlucmakiola.clockula.testing.worldClockHarness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.ZoneId
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * §5.9 — 22 cases over the **real** [WorldClockViewModel], the real source, the
 * real directory, the real repository across [FakeWorldClockDao] (so the real
 * `addIfAbsent` and `reorder` transactions run) and a real DataStore under a
 * `@TempDir`. There is no engine to go through: every verb is a repository or
 * preference write (D1).
 */
class WorldClockViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    private val europeanZoneIds: List<String> =
        ZoneId.getAvailableZoneIds().filter { it.startsWith("Europe/") }.sorted()

    private fun storedClocks(count: Int): List<WorldClockEntity> =
        europeanZoneIds.take(count).mapIndexed { index, zoneId ->
            WorldClockEntity(id = index + 1L, zoneId = zoneId, label = null, sortOrder = index)
        }

    /** Two harnesses in one test need two DataStore files: one file, one owner. */
    private fun storeDir(tempDir: Path, name: String): Path =
        Files.createDirectories(tempDir.resolve(name))

    private fun TestScope.collecting(harness: WorldClockHarness): WorldClockHarness = harness.also {
        backgroundScope.launch { it.viewModel.state.collect {} }
    }

    private fun WorldClockHarness.loaded(): WorldClockUiState.Loaded =
        viewModel.state.value as WorldClockUiState.Loaded

    /** §5.9 #1 */
    @Test
    fun `the tab starts out loading, then lands empty and ready to add`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = collecting(worldClockHarness(tempDir))

            assertThat(harness.viewModel.state.value).isEqualTo(WorldClockUiState.Loading)
            advanceUntilIdle()
            assertThat(harness.loaded().rows).isEmpty()
            assertThat(harness.loaded().canAdd).isTrue()
        }

    /** §5.9 #2 */
    @Test
    fun `with no home zone stored the face is the device's own`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))

            advanceUntilIdle()

            assertThat(harness.loaded().home.zoneId).isEqualTo(harness.zones.current().id)
        }

    /** §5.9 #3 */
    @Test
    fun `picking a city in ADD mode stores it and shows it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.viewModel.onOpenAddPicker()
            advanceUntilIdle()

            harness.viewModel.onPickZone("Europe/Berlin")
            advanceUntilIdle()

            assertThat(harness.stored().map { it.zoneId }).containsExactly("Europe/Berlin")
            assertThat(harness.loaded().rows.map { it.zoneId }).containsExactly("Europe/Berlin")
        }

    /** §5.9 #4 */
    @Test
    fun `picking a city the tab already has adds nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val dao = FakeWorldClockDao(
                listOf(WorldClockEntity(id = 1L, zoneId = "Europe/Berlin", label = null, sortOrder = 0)),
            )
            val harness = collecting(worldClockHarness(tempDir, dao = dao))
            harness.viewModel.onOpenAddPicker()
            advanceUntilIdle()

            harness.viewModel.onPickZone("Europe/Berlin")
            advanceUntilIdle()

            assertThat(harness.stored()).hasSize(1)
        }

    /** §5.9 #5 */
    @Test
    fun `the cap is reached at twenty-four cities, not before`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val full = collecting(
                worldClockHarness(
                    storeDir(tempDir, "full"),
                    dao = FakeWorldClockDao(storedClocks(WorldClocks.MAX)),
                ),
            )
            advanceUntilIdle()

            assertThat(full.loaded().canAdd).isFalse()

            val room = collecting(
                worldClockHarness(
                    storeDir(tempDir, "room"),
                    dao = FakeWorldClockDao(storedClocks(WorldClocks.MAX - 1)),
                ),
            )
            advanceUntilIdle()

            assertThat(room.loaded().canAdd).isTrue()
        }

    /** §5.9 #6 */
    @Test
    fun `a twenty-fifth city is refused rather than written`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(
                worldClockHarness(tempDir, dao = FakeWorldClockDao(storedClocks(WorldClocks.MAX))),
            )
            harness.viewModel.onOpenAddPicker()
            advanceUntilIdle()

            harness.viewModel.onPickZone("Pacific/Kiritimati")
            advanceUntilIdle()

            assertThat(harness.stored()).hasSize(WorldClocks.MAX)
            assertThat(harness.stored().map { it.zoneId }).doesNotContain("Pacific/Kiritimati")
        }

    /** §5.9 #7 */
    @Test
    fun `a blank or non-IANA id writes nothing and does not throw`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.viewModel.onOpenAddPicker()
            advanceUntilIdle()

            harness.viewModel.onPickZone("")
            harness.viewModel.onPickZone("Not/AZone")
            advanceUntilIdle()

            assertThat(harness.stored()).isEmpty()
        }

    /** §5.9 #8 */
    @Test
    fun `removing a row leaves the others in their order`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(
                worldClockHarness(tempDir, dao = FakeWorldClockDao(storedClocks(3))),
            )
            advanceUntilIdle()

            harness.viewModel.onRemove(2L)
            advanceUntilIdle()

            assertThat(harness.stored().map { it.id }).containsExactly(1L, 3L).inOrder()
        }

    /** §5.9 #9 */
    @Test
    fun `moving a row up rewrites the stored order and the emitted one`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(
                worldClockHarness(tempDir, dao = FakeWorldClockDao(storedClocks(3))),
            )
            advanceUntilIdle()

            harness.viewModel.onMoveUp(2L)
            advanceUntilIdle()

            assertThat(harness.stored().map { it.id }).containsExactly(2L, 1L, 3L).inOrder()
            assertThat(harness.loaded().rows.map { it.id }).containsExactly(2L, 1L, 3L).inOrder()
        }

    /** §5.9 #10 */
    @Test
    fun `moving the first row up changes nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val dao = FakeWorldClockDao(storedClocks(3))
            val harness = collecting(worldClockHarness(tempDir, dao = dao))
            advanceUntilIdle()
            val before = dao.stored

            harness.viewModel.onMoveUp(1L)
            advanceUntilIdle()

            assertThat(dao.stored).isEqualTo(before)
        }

    /** §5.9 #11 */
    @Test
    fun `moving the last row down changes nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val dao = FakeWorldClockDao(storedClocks(3))
            val harness = collecting(worldClockHarness(tempDir, dao = dao))
            advanceUntilIdle()
            val before = dao.stored

            harness.viewModel.onMoveDown(3L)
            advanceUntilIdle()

            assertThat(dao.stored).isEqualTo(before)
        }

    /** §5.9 #12 */
    @Test
    fun `a drag writes the order it was given`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(
                worldClockHarness(tempDir, dao = FakeWorldClockDao(storedClocks(3))),
            )
            advanceUntilIdle()

            harness.viewModel.onReorder(listOf(3L, 1L, 2L))
            advanceUntilIdle()

            assertThat(harness.stored().map { it.id }).containsExactly(3L, 1L, 2L).inOrder()
        }

    /** §5.9 #13 */
    @Test
    fun `picking a city in HOME mode stores it as the home zone`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.viewModel.onOpenHomePicker()
            advanceUntilIdle()

            harness.viewModel.onPickZone("Asia/Tokyo")
            advanceUntilIdle()

            assertThat(harness.storedHomeZoneId()).isEqualTo("Asia/Tokyo")
            assertThat(harness.loaded().home.zoneId).isEqualTo("Asia/Tokyo")
        }

    /** §5.9 #14 */
    @Test
    fun `picking the device zone clears the stored home zone`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.settings.setHomeZoneId("Asia/Tokyo")
            harness.viewModel.onOpenHomePicker()
            advanceUntilIdle()

            harness.viewModel.onPickDeviceZone()
            advanceUntilIdle()

            assertThat(harness.storedHomeZoneId()).isNull()
            assertThat(harness.loaded().home.zoneId).isEqualTo(harness.zones.current().id)
        }

    /** §5.9 #15 */
    @Test
    fun `a zone change needs no receiver, only the next tick`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            advanceUntilIdle()

            harness.zones.zone = ZoneId.of("Asia/Tokyo")
            harness.ticker.tick()
            advanceUntilIdle()

            assertThat(harness.loaded().home.zoneId).isEqualTo("Asia/Tokyo")
        }

    /** §5.9 #16 */
    @Test
    fun `a home zone the device no longer knows falls back to the device's own`(
        @TempDir tempDir: Path,
    ) = runTest(main.dispatcher) {
        val harness = collecting(worldClockHarness(tempDir))

        harness.settings.setHomeZoneId("Mars/Olympus")
        advanceUntilIdle()

        assertThat(harness.loaded().home.zoneId).isEqualTo(harness.zones.current().id)
    }

    /** #24 — the device's zone appears as a temporary row while it is not on home time. */
    @Test
    fun `travelling away from a stored home shows a local row`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.settings.setHomeZoneId("Europe/Berlin")
            advanceUntilIdle()
            assertThat(harness.loaded().local).isNull()

            harness.zones.zone = ZoneId.of("Asia/Tokyo")
            harness.ticker.tick()
            advanceUntilIdle()

            val local = harness.loaded().local
            assertThat(local?.zoneId).isEqualTo("Asia/Tokyo")
            assertThat(local?.id).isEqualTo(WorldClockRows.LOCAL_ROW_ID)
            assertThat(harness.loaded().home.zoneId).isEqualTo("Europe/Berlin")
            assertThat(harness.loaded().rows).isEmpty()
            assertThat(harness.stored()).isEmpty()

            // Back home, on the next tick, with nothing to clean up.
            harness.zones.zone = ZoneId.of("Europe/Berlin")
            harness.ticker.tick()
            advanceUntilIdle()

            assertThat(harness.loaded().local).isNull()
        }

    /** #24 */
    @Test
    fun `the switch turns the local row off`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.zones.zone = ZoneId.of("Asia/Tokyo")
            harness.settings.setHomeZoneId("Europe/Berlin")
            advanceUntilIdle()
            assertThat(harness.loaded().local).isNotNull()

            harness.settings.setAutomaticLocalClock(false)
            advanceUntilIdle()

            assertThat(harness.loaded().local).isNull()
        }

    /** #24 — a saved city on the local offset already shows the local time. */
    @Test
    fun `a saved city on the device's offset hides the local row`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val dao = FakeWorldClockDao(
                listOf(WorldClockEntity(id = 1L, zoneId = "Asia/Seoul", label = null, sortOrder = 0)),
            )
            val harness = collecting(worldClockHarness(tempDir, dao = dao))
            harness.zones.zone = ZoneId.of("Asia/Tokyo")
            harness.settings.setHomeZoneId("Europe/Berlin")
            advanceUntilIdle()

            assertThat(harness.loaded().local).isNull()
            assertThat(harness.loaded().rows.map { it.zoneId }).containsExactly("Asia/Seoul")
        }

    /** §5.9 #17 */
    @Test
    fun `the picker's query filters its rows and clearing it restores them`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.names.cities = mapOf(
                "America/New_York" to "New York",
                "Europe/Berlin" to "Berlin",
            )
            harness.zones.availableIds = setOf("America/New_York", "Europe/Berlin")
            harness.viewModel.onOpenAddPicker()
            advanceUntilIdle()
            val all = harness.viewModel.picker.value?.rows.orEmpty().size

            harness.viewModel.onQueryChange("york")
            advanceUntilIdle()
            val filtered = harness.viewModel.picker.value?.rows.orEmpty()

            assertThat(filtered).hasSize(1)

            harness.viewModel.onQueryChange("")
            advanceUntilIdle()

            assertThat(harness.viewModel.picker.value?.rows.orEmpty()).hasSize(all)
        }

    /** §5.9 #18 */
    @Test
    fun `dismissing the picker closes it and forgets the query`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            harness.viewModel.onOpenAddPicker()
            harness.viewModel.onQueryChange("york")
            advanceUntilIdle()

            harness.viewModel.onDismissPicker()
            advanceUntilIdle()

            assertThat(harness.viewModel.picker.value).isNull()

            harness.viewModel.onOpenAddPicker()
            advanceUntilIdle()

            assertThat(harness.viewModel.picker.value?.query).isEmpty()
        }

    /** §5.9 #19 */
    @Test
    fun `the cadence is the ticker's, never a delay at a call site`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))

            advanceUntilIdle()

            assertThat(harness.ticker.requestedUnits).containsExactly(WorldClockDefaults.tickFor(showSeconds = false))
            assertThat(harness.ticker.requestedPeriods).isEmpty()
        }

    /** #29: how home is drawn is not something the tab ticks for. */
    @Test
    fun `the compact home clock reaches the tab without restarting the ticker`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            advanceUntilIdle()
            assertThat(harness.loaded().compactHome).isFalse()

            harness.settings.setCompactHomeClock(true)
            advanceUntilIdle()

            assertThat(harness.loaded().compactHome).isTrue()
            assertThat(harness.ticker.requestedUnits).containsExactly(WorldClockDefaults.tickFor(showSeconds = false))
        }

    /** #23: the tab wakes every second only while the user asked for seconds. */
    @Test
    fun `turning seconds on and off moves the cadence with it`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            advanceUntilIdle()
            assertThat(harness.loaded().showSeconds).isFalse()

            harness.settings.setWorldClockSeconds(true)
            advanceUntilIdle()
            assertThat(harness.loaded().showSeconds).isTrue()

            harness.settings.setWorldClockSeconds(false)
            advanceUntilIdle()
            assertThat(harness.loaded().showSeconds).isFalse()

            assertThat(harness.ticker.requestedUnits).containsExactly(
                WorldClockDefaults.tickFor(showSeconds = false),
                WorldClockDefaults.tickFor(showSeconds = true),
                WorldClockDefaults.tickFor(showSeconds = false),
            ).inOrder()
        }

    /** #23 */
    @Test
    fun `with seconds off a second of wall clock changes nothing`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(
                worldClockHarness(tempDir, dao = FakeWorldClockDao(storedClocks(1))),
            )
            advanceUntilIdle()
            val before = harness.loaded()

            harness.wallClock.advance(1.seconds)
            harness.ticker.tick()
            advanceUntilIdle()

            assertThat(harness.loaded()).isEqualTo(before)
        }

    /** #23: a minute-long cadence must not make a zone change wait a minute. */
    @Test
    fun `a zone change shows at once even between minute ticks`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            advanceUntilIdle()
            assertThat(harness.loaded().home.zoneId).isEqualTo("Europe/Berlin")

            harness.zones.zone = ZoneId.of("Asia/Tokyo")
            harness.clockChanges.fire()
            advanceUntilIdle()

            assertThat(harness.loaded().home.zoneId).isEqualTo("Asia/Tokyo")
        }

    /** #23: a set clock shows at once, and the tick restarts against the new time. */
    @Test
    fun `a clock set shows at once and restarts the minute tick`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(worldClockHarness(tempDir))
            advanceUntilIdle()
            val before = harness.loaded().home.time

            harness.wallClock.advance(5.minutes)
            harness.clockChanges.fire()
            advanceUntilIdle()

            assertThat(harness.loaded().home.time).isEqualTo(before.plusMinutes(5))
            assertThat(harness.ticker.requestedUnits).containsExactly(
                WorldClockDefaults.tickFor(showSeconds = false),
                WorldClockDefaults.tickFor(showSeconds = false),
            )
        }

    /** §5.9 #20, with #23's seconds on. */
    @Test
    fun `a second of wall clock moves the face and the rows when seconds are on`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val harness = collecting(
                worldClockHarness(tempDir, dao = FakeWorldClockDao(storedClocks(1))),
            )
            harness.settings.setWorldClockSeconds(true)
            advanceUntilIdle()
            val before = harness.loaded()

            harness.wallClock.advance(1.seconds)
            harness.ticker.tick()
            advanceUntilIdle()

            val after = harness.loaded()
            assertThat(after.home.time).isEqualTo(before.home.time.plusSeconds(1))
            assertThat(after.rows.single().time).isEqualTo(before.rows.single().time?.plusSeconds(1))
        }

    /** §5.9 #21 */
    @Test
    fun `one rotten zone id does not take the tab down`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val dao = FakeWorldClockDao(
                listOf(WorldClockEntity(id = 1L, zoneId = "Mars/Olympus", label = null, sortOrder = 0)),
            )
            val harness = collecting(worldClockHarness(tempDir, dao = dao))

            advanceUntilIdle()

            assertThat(harness.loaded().rows.single().known).isFalse()
        }

    /**
     * §5.9 #22 — the cities follow a per-app language change. The ViewModel and
     * its upstream survive the Activity recreation AppCompat does for
     * `core-locale`, so a cache above `ZoneDirectory` would keep every row in
     * the old language while the ICU zone name under the face switched.
     */
    @Test
    fun `a language change renames the rows on the next tick`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val dao = FakeWorldClockDao(
                listOf(WorldClockEntity(id = 1L, zoneId = "Europe/Berlin", label = null, sortOrder = 0)),
            )
            val harness = collecting(worldClockHarness(tempDir, dao = dao))
            harness.names.cities = mapOf("Europe/Berlin" to "Berlin")
            advanceUntilIdle()
            assertThat(harness.loaded().rows.single().name).isEqualTo("Berlin")

            harness.names.localeTag = "uk"
            harness.names.cities = mapOf("Europe/Berlin" to "Берлін")
            harness.ticker.tick()
            advanceUntilIdle()

            assertThat(harness.loaded().rows.single().name).isEqualTo("Берлін")
        }

    /** #23: with the tick a minute long, a resume is what brings a new language in. */
    @Test
    fun `a resume renames the rows without waiting for a tick`(@TempDir tempDir: Path) =
        runTest(main.dispatcher) {
            val dao = FakeWorldClockDao(
                listOf(WorldClockEntity(id = 1L, zoneId = "Europe/Berlin", label = null, sortOrder = 0)),
            )
            val harness = collecting(worldClockHarness(tempDir, dao = dao))
            harness.names.cities = mapOf("Europe/Berlin" to "Berlin")
            advanceUntilIdle()

            harness.names.localeTag = "uk"
            harness.names.cities = mapOf("Europe/Berlin" to "Берлін")
            harness.viewModel.onResumed()
            advanceUntilIdle()

            assertThat(harness.loaded().rows.single().name).isEqualTo("Берлін")
        }
}
