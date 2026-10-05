package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ClockWidgetTapTargetTest {

    @Test
    fun `null parses to Alarms, so clock widgets placed before the setting existed open Alarms`() {
        assertThat(parseClockWidgetTapTarget(null)).isEqualTo(ClockWidgetTapTarget.ALARMS)
    }

    @Test
    fun `an unknown name parses to Alarms`() {
        assertThat(parseClockWidgetTapTarget("Nonexistent")).isEqualTo(ClockWidgetTapTarget.ALARMS)
        assertThat(parseClockWidgetTapTarget("")).isEqualTo(ClockWidgetTapTarget.ALARMS)
    }

    @Test
    fun `each tap target's own name round-trips`() {
        ClockWidgetTapTarget.entries.forEach { target ->
            assertThat(parseClockWidgetTapTarget(target.name)).isEqualTo(target)
        }
    }
}
