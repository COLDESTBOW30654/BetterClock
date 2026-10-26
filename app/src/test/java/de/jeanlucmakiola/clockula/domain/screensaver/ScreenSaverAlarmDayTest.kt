package de.jeanlucmakiola.clockula.domain.screensaver

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ScreenSaverAlarmDayTest {

    /** A Thursday. */
    private val today = LocalDate.parse("2026-10-22")

    @Test
    fun `today and the next six days are named by their weekday alone`() {
        for (days in 0L..6L) {
            assertThat(ScreenSaverAlarmDay.weekdayIsEnough(today.plusDays(days), today)).isTrue()
        }
    }

    @Test
    fun `a week away is the same weekday as today, so it carries its date`() {
        assertThat(ScreenSaverAlarmDay.weekdayIsEnough(today.plusDays(7), today)).isFalse()
    }

    @Test
    fun `a skipped weekly alarm two weeks away carries its date`() {
        assertThat(ScreenSaverAlarmDay.weekdayIsEnough(today.plusDays(14), today)).isFalse()
    }
}
