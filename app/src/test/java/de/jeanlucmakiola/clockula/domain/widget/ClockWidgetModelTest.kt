package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.WorldClock
import org.junit.jupiter.api.Test

class ClockWidgetModelTest {

    private fun clock(id: Long, zoneId: String, sortOrder: Int = 0) =
        WorldClock(id = id, zoneId = zoneId, label = null, sortOrder = sortOrder)

    @Test
    fun `no world clocks is empty`() {
        assertThat(ClockWidgetPresenter.present(emptyList())).isEmpty()
    }

    @Test
    fun `a non-IANA zone id is dropped`() {
        val clocks = listOf(clock(1, "Not/AZone"), clock(2, "Europe/Berlin"))

        val selected = ClockWidgetPresenter.present(clocks)

        assertThat(selected.map { it.zoneId }).containsExactly("Europe/Berlin")
    }

    @Test
    fun `at most three cities are shown, in stored order`() {
        val clocks = listOf(
            clock(1, "Europe/Berlin", sortOrder = 0),
            clock(2, "America/New_York", sortOrder = 1),
            clock(3, "Asia/Tokyo", sortOrder = 2),
            clock(4, "Australia/Sydney", sortOrder = 3),
        )

        val selected = ClockWidgetPresenter.present(clocks)

        assertThat(selected).hasSize(ClockWidgetPresenter.MAX_CITIES)
        assertThat(selected.map { it.zoneId }).containsExactly(
            "Europe/Berlin", "America/New_York", "Asia/Tokyo",
        ).inOrder()
    }
}
