package de.jeanlucmakiola.clockula.ui.alarms

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import org.junit.jupiter.api.Test

/**
 * The chooser dialog filters the list already on screen, so the question and
 * the list behind it agree — one source, one order, no second ticker (M9 D13).
 */
class DismissChooserTest {

    private fun row(id: Long, hour: Int) = AlarmRowState(
        id = id,
        time = TimeOfDay(hour, 0),
        label = "",
        enabled = true,
        repeatDays = RepeatDays.NONE,
        nextFire = NextFireLabel.NotScheduled,
        snoozed = false,
        ringing = false,
        skippingNext = false,
        isNext = false,
    )

    private val rows = listOf(row(1L, 6), row(2L, 7), row(3L, 8))

    @Test
    fun `the chosen rows keep the list's own order, not the candidates'`() {
        assertThat(DismissChooser.rowsFor(rows, listOf(3L, 1L)).map { it.id })
            .containsExactly(1L, 3L).inOrder()
    }

    @Test
    fun `a candidate the list does not hold is skipped`() {
        assertThat(DismissChooser.rowsFor(rows, listOf(2L, 99L)).map { it.id }).containsExactly(2L)
    }

    @Test
    fun `no candidates means no rows`() {
        assertThat(DismissChooser.rowsFor(rows, emptyList())).isEmpty()
    }

    @Test
    fun `a duplicated candidate appears once`() {
        assertThat(DismissChooser.rowsFor(rows, listOf(2L, 2L, 2L)).map { it.id }).containsExactly(2L)
    }

    @Test
    fun `an empty list answers with nothing and throws nothing`() {
        assertThat(DismissChooser.rowsFor(emptyList(), listOf(1L, 2L))).isEmpty()
    }
}
