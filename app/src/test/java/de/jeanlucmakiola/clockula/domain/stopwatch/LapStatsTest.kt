package de.jeanlucmakiola.clockula.domain.stopwatch

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Lap
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * §5.3 — 14 cases. Best and worst, and the three rules the roadmap left open
 * (D7): three laps before anything is emphasised, ties to the earliest lap, and
 * all-equal means neither.
 */
class LapStatsTest {

    /** Laps at the given splits, indexed from one, with the cumulative that follows. */
    private fun lapsOf(vararg splits: Long): List<Lap> {
        var running = Duration.ZERO
        return splits.map { it.seconds }.mapIndexed { position, split ->
            running += split
            Lap(index = position + 1, split = split, cumulative = running)
        }
    }

    /** §5.3 #1 */
    @Test
    fun `no laps has no best and no worst`() {
        val stats = LapStats.of(emptyList())

        assertThat(stats).isEqualTo(LapStats(bestIndex = null, worstIndex = null))
    }

    /** §5.3 #2 */
    @Test
    fun `one lap has nothing to compare itself to`() {
        val stats = LapStats.of(lapsOf(10))

        assertThat(stats).isEqualTo(LapStats(bestIndex = null, worstIndex = null))
    }

    /** §5.3 #3 */
    @Test
    fun `two laps would mark every row, so neither is marked`() {
        val stats = LapStats.of(lapsOf(10, 4))

        assertThat(stats).isEqualTo(LapStats(bestIndex = null, worstIndex = null))
    }

    /** §5.3 #4 */
    @Test
    fun `three laps name the fastest and the slowest`() {
        val stats = LapStats.of(lapsOf(10, 4, 7))

        assertThat(stats).isEqualTo(LapStats(bestIndex = 2, worstIndex = 1))
    }

    /** §5.3 #5 */
    @Test
    fun `three identical laps are not a run with a best and a worst in it`() {
        val stats = LapStats.of(lapsOf(7, 7, 7))

        assertThat(stats).isEqualTo(LapStats(bestIndex = null, worstIndex = null))
    }

    /** §5.3 #6 */
    @Test
    fun `a tie for fastest goes to the earlier lap`() {
        val stats = LapStats.of(lapsOf(9, 4, 4))

        assertThat(stats.bestIndex).isEqualTo(2)
    }

    /** §5.3 #7 */
    @Test
    fun `a tie for slowest goes to the earlier lap`() {
        val stats = LapStats.of(lapsOf(4, 9, 9))

        assertThat(stats.worstIndex).isEqualTo(2)
    }

    /** §5.3 #8 */
    @Test
    fun `a lap is never both the best and the worst`() {
        val runs = listOf(
            lapsOf(10, 4, 7),
            lapsOf(1, 1, 2),
            lapsOf(5, 5, 5, 9),
        )

        val collisions = runs.map(LapStats::of)
            .filter { it.bestIndex != null && it.bestIndex == it.worstIndex }

        assertThat(collisions).isEmpty()
    }

    /** §5.3 #9 */
    @Test
    fun `the emphasis of a lap is the one its index earned`() {
        val stats = LapStats.of(lapsOf(10, 4, 7))

        assertThat(listOf(1, 2, 3).map(stats::emphasisFor))
            .containsExactly(LapEmphasis.WORST, LapEmphasis.BEST, LapEmphasis.NONE)
            .inOrder()
    }

    /** §5.3 #10 */
    @Test
    fun `an index that is not in the run carries no emphasis`() {
        val stats = LapStats.of(lapsOf(10, 4, 7))

        assertThat(stats.emphasisFor(99)).isEqualTo(LapEmphasis.NONE)
    }

    /** §5.3 #11 */
    @Test
    fun `it reads splits, not positions`() {
        val ascending = lapsOf(10, 4, 7, 8)

        val descending = LapStats.of(ascending.reversed())

        assertThat(descending).isEqualTo(LapStats.of(ascending))
    }

    /** §5.3 #12 */
    @Test
    fun `a zero-length split is the fastest lap there is`() {
        val stats = LapStats.of(lapsOf(10, 0, 7))

        assertThat(stats.bestIndex).isEqualTo(2)
    }

    /** §5.3 #13 */
    @Test
    fun `exactly one lap is best and exactly one is worst`() {
        val laps = lapsOf(10, 4, 7, 8, 6)
        val stats = LapStats.of(laps)

        val emphases = laps.map { stats.emphasisFor(it.index) }

        assertThat(emphases.count { it == LapEmphasis.BEST }).isEqualTo(1)
        assertThat(emphases.count { it == LapEmphasis.WORST }).isEqualTo(1)
    }

    /** §5.3 #14 */
    @Test
    fun `emphasis needs three laps, and the constant is the rule`() {
        assertThat(LapStats.MIN_LAPS).isEqualTo(3)
    }
}
