package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.time.DayOfWeek

/** The day selector's column order is the locale's, not a hardcoded Monday (M5 D28). */
class RepeatDaysOrderTest {

    @Test
    fun `a monday-first locale runs monday to sunday`() {
        val order = RepeatDaysOrder.startingAt(DayOfWeek.MONDAY)

        assertThat(order).containsExactlyElementsIn(DayOfWeek.entries).inOrder()
    }

    @Test
    fun `a sunday-first locale wraps saturday to the end`() {
        val order = RepeatDaysOrder.startingAt(DayOfWeek.SUNDAY)

        assertThat(order).containsExactly(
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
        ).inOrder()
    }

    @Test
    fun `a saturday-first locale wraps two days to the end`() {
        val order = RepeatDaysOrder.startingAt(DayOfWeek.SATURDAY)

        assertThat(order).containsExactly(
            DayOfWeek.SATURDAY,
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        ).inOrder()
    }

    @Test
    fun `every locale gets all seven days, beginning with its own`() {
        for (first in DayOfWeek.entries) {
            val order = RepeatDaysOrder.startingAt(first)

            assertWithMessage("starting at %s", first)
                .that(order.distinct().size to order.firstOrNull())
                .isEqualTo(7 to first)
        }
    }
}
