package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.NEW_YORK
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import org.junit.jupiter.api.Test

/**
 * A new alarm's time is the next whole hour *that actually arrives* — resolved
 * in the device zone, so a spring-forward night cannot offer 02:00 (M5 D23).
 */
class AlarmDefaultsTest {

    @Test
    fun `a time inside the hour rounds up to the next one`() {
        val time = AlarmDefaults.nextWholeHour(instantAt(BERLIN, "2026-06-10T06:12"), BERLIN)

        assertThat(time).isEqualTo(TimeOfDay(7, 0))
    }

    @Test
    fun `exactly on the hour is never now`() {
        val time = AlarmDefaults.nextWholeHour(instantAt(BERLIN, "2026-06-10T06:00"), BERLIN)

        assertThat(time).isEqualTo(TimeOfDay(7, 0))
    }

    @Test
    fun `late in the evening wraps to midnight`() {
        val time = AlarmDefaults.nextWholeHour(instantAt(BERLIN, "2026-06-10T23:40"), BERLIN)

        assertThat(time).isEqualTo(TimeOfDay(0, 0))
    }

    @Test
    fun `exactly on the last hour of the day wraps to midnight`() {
        val time = AlarmDefaults.nextWholeHour(instantAt(BERLIN, "2026-06-10T23:00"), BERLIN)

        assertThat(time).isEqualTo(TimeOfDay(0, 0))
    }

    @Test
    fun `the spring-forward gap is skipped, because 02 00 never happens`() {
        val time = AlarmDefaults.nextWholeHour(offsetInstant("2026-03-29T01:30+01:00"), BERLIN)

        assertThat(time).isEqualTo(TimeOfDay(3, 0))
    }

    @Test
    fun `the first pass of a fall-back night gets the hour it is in`() {
        val time = AlarmDefaults.nextWholeHour(offsetInstant("2026-10-25T01:30+02:00"), BERLIN)

        assertThat(time).isEqualTo(TimeOfDay(2, 0))
    }

    @Test
    fun `the shape is the same in any zone`() {
        val time = AlarmDefaults.nextWholeHour(instantAt(NEW_YORK, "2026-06-10T06:12"), NEW_YORK)

        assertThat(time).isEqualTo(TimeOfDay(7, 0))
    }
}
