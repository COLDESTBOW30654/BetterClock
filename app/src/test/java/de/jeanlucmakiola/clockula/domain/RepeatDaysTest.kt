package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek

/**
 * The repeat mask: bit `n` is ISO day `n + 1`, so Monday is bit 0 and Sunday
 * bit 6. M9 translates to the platform's Calendar constants at the intent
 * boundary — storage never does.
 */
class RepeatDaysTest {

    @Test
    fun `NONE repeats on no day`() {
        val days = RepeatDays.NONE

        assertThat(days.mask).isEqualTo(0)
        assertThat(days.days).isEmpty()
        assertThat(days.isRepeating).isFalse()
    }

    @Test
    fun `Monday is bit zero`() {
        assertThat(RepeatDays.of(DayOfWeek.MONDAY).mask).isEqualTo(1)
    }

    @Test
    fun `Sunday is bit six`() {
        assertThat(RepeatDays.of(DayOfWeek.SUNDAY).mask).isEqualTo(64)
    }

    @Test
    fun `EVERY_DAY is all seven days`() {
        val days = RepeatDays.EVERY_DAY

        assertThat(days.mask).isEqualTo(127)
        assertThat(days.days).containsExactlyElementsIn(DayOfWeek.entries)
    }

    @Test
    fun `WEEKDAYS is Monday to Friday`() {
        val days = RepeatDays.WEEKDAYS

        assertThat(days.mask).isEqualTo(31)
        assertThat(days.days)
            .containsExactly(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
            )
            .inOrder()
    }

    @Test
    fun `WEEKENDS is Saturday and Sunday`() {
        val days = RepeatDays.WEEKENDS

        assertThat(days.mask).isEqualTo(96)
        assertThat(days.days).containsExactly(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).inOrder()
    }

    @Test
    fun `every mask round-trips through its day set`() {
        val roundTripped = (0..RepeatDays.ALL_MASK).map { RepeatDays.of(RepeatDays.fromMask(it).days).mask }

        assertThat(roundTripped).containsExactlyElementsIn(0..RepeatDays.ALL_MASK).inOrder()
    }

    @Test
    fun `days come back in Monday-first order`() {
        val days = RepeatDays.of(DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY)

        assertThat(days.days.toList())
            .containsExactly(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY)
            .inOrder()
    }

    @Test
    fun `a stored mask with high bits set is sanitised`() {
        val days = RepeatDays.fromMask(0b1_0000_0001)

        assertThat(days.mask).isEqualTo(1)
        assertThat(days.days).containsExactly(DayOfWeek.MONDAY)
    }

    @Test
    fun `a negative stored mask keeps only the seven day bits`() {
        val days = RepeatDays.fromMask(-1)

        assertThat(days.mask).isEqualTo(127)
        assertThat(days.days).hasSize(7)
    }

    @Test
    fun `adding, removing and testing a day`() {
        val monday = RepeatDays.of(DayOfWeek.MONDAY)

        assertThat(DayOfWeek.MONDAY in monday).isTrue()
        assertThat(DayOfWeek.TUESDAY in monday).isFalse()
        assertThat((monday + DayOfWeek.TUESDAY).days)
            .containsExactly(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)
            .inOrder()
        assertThat(monday + DayOfWeek.MONDAY).isEqualTo(monday)
        assertThat(monday - DayOfWeek.TUESDAY).isEqualTo(monday)
        assertThat(monday - DayOfWeek.MONDAY).isEqualTo(RepeatDays.NONE)
    }
}
