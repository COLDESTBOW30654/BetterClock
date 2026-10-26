package de.jeanlucmakiola.clockula.ui.alarms

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** The M3 pickers' UTC-midnight millis ↔ the app's local dates, with no zone in between. */
class PickerDatesTest {

    @Test
    fun `a date is its UTC midnight and back`() {
        val date = LocalDate.of(2026, 10, 28)
        val millis = PickerDates.toMillis(date)

        assertThat(millis).isEqualTo(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        assertThat(PickerDates.toDate(millis)).isEqualTo(date)
    }

    @Test
    fun `any instant within the UTC day reads as that day`() {
        val date = LocalDate.of(2026, 10, 28)

        assertThat(PickerDates.toDate(PickerDates.toMillis(date) + 86_399_999L)).isEqualTo(date)
    }

    @Test
    fun `dates before the epoch convert too`() {
        val date = LocalDate.of(1969, 12, 31)

        assertThat(PickerDates.toDate(PickerDates.toMillis(date))).isEqualTo(date)
    }

    @Test
    fun `nothing before the earliest date is selectable`() {
        val earliest = LocalDate.of(2026, 10, 21)
        val selectable = PickerDates.from(earliest)

        assertThat(selectable.isSelectableDate(PickerDates.toMillis(earliest.minusDays(1)))).isFalse()
        assertThat(selectable.isSelectableDate(PickerDates.toMillis(earliest))).isTrue()
        assertThat(selectable.isSelectableYear(2025)).isFalse()
        assertThat(selectable.isSelectableYear(2026)).isTrue()
    }
}
