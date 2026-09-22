package de.jeanlucmakiola.clockula.domain.worldclock

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.BERLIN
import org.junit.jupiter.api.Test
import java.time.ZoneId

/**
 * §5.4 — 13 cases. The cap is a constant with a reason (D12), the two moves are
 * always a permutation of their input (D13), and a home zone the device no
 * longer knows degrades to the device's own rather than throwing (D6).
 */
class WorldClocksTest {

    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")

    /** §5.4 #1 */
    @Test
    fun `the list is capped at one clock per hour of the day`() {
        assertThat(WorldClocks.MAX).isEqualTo(24)
    }

    /** §5.4 #2 */
    @Test
    fun `moving up swaps a row with the one before it`() {
        assertThat(WorldClocks.moveUp(listOf(1L, 2L, 3L), 2L))
            .containsExactly(2L, 1L, 3L).inOrder()
    }

    /** §5.4 #3 */
    @Test
    fun `moving the first row up is a no-op`() {
        assertThat(WorldClocks.moveUp(listOf(1L, 2L, 3L), 1L))
            .containsExactly(1L, 2L, 3L).inOrder()
    }

    /** §5.4 #4 */
    @Test
    fun `moving an id the list does not hold is a no-op`() {
        assertThat(WorldClocks.moveUp(listOf(1L, 2L, 3L), 9L))
            .containsExactly(1L, 2L, 3L).inOrder()
    }

    /** §5.4 #5 */
    @Test
    fun `moving inside an empty list is an empty list`() {
        assertThat(WorldClocks.moveUp(emptyList(), 1L)).isEmpty()
    }

    /** §5.4 #6 */
    @Test
    fun `a single row cannot move in either direction`() {
        assertThat(WorldClocks.moveUp(listOf(1L), 1L)).containsExactly(1L)
        assertThat(WorldClocks.moveDown(listOf(1L), 1L)).containsExactly(1L)
    }

    /** §5.4 #7 */
    @Test
    fun `moving down swaps a row with the one after it`() {
        assertThat(WorldClocks.moveDown(listOf(1L, 2L, 3L), 2L))
            .containsExactly(1L, 3L, 2L).inOrder()
    }

    /** §5.4 #8 */
    @Test
    fun `moving the last row down is a no-op`() {
        assertThat(WorldClocks.moveDown(listOf(1L, 2L, 3L), 3L))
            .containsExactly(1L, 2L, 3L).inOrder()
    }

    /** §5.4 #9 */
    @Test
    fun `a move is always a permutation, never a loss`() {
        val ids = listOf(5L, 4L, 3L, 2L, 1L)

        for (id in ids) {
            assertThat(WorldClocks.moveUp(ids, id)).containsExactlyElementsIn(ids)
            assertThat(WorldClocks.moveDown(ids, id)).containsExactlyElementsIn(ids)
        }
    }

    /** §5.4 #10 */
    @Test
    fun `up and down are inverses in the middle of a list`() {
        val ids = listOf(1L, 2L, 3L)

        val there = WorldClocks.moveUp(ids, 2L)
        val back = WorldClocks.moveDown(there, 2L)

        assertThat(back).containsExactlyElementsIn(ids).inOrder()
    }

    /** §5.4 #11 */
    @Test
    fun `no stored home zone means the device's own`() {
        assertThat(HomeZone.resolve(null, BERLIN)).isEqualTo(BERLIN)
    }

    /** §5.4 #12 */
    @Test
    fun `a stored home zone wins, trimmed`() {
        assertThat(HomeZone.resolve("Asia/Tokyo", BERLIN)).isEqualTo(tokyo)
        assertThat(HomeZone.resolve("  Asia/Tokyo  ", BERLIN)).isEqualTo(tokyo)
    }

    /** §5.4 #13 */
    @Test
    fun `a blank, unknown or fixed-offset home zone degrades to the device's own`() {
        assertThat(HomeZone.resolve("", BERLIN)).isEqualTo(BERLIN)
        assertThat(HomeZone.resolve("Not/AZone", BERLIN)).isEqualTo(BERLIN)
        assertThat(HomeZone.resolve("+02:00", BERLIN)).isEqualTo(BERLIN)
    }
}
