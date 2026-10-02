package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class StopwatchWidgetSettingsTest {

    @Test
    fun `null parses to Card, so instances placed before styles existed keep their face`() {
        assertThat(parseStopwatchWidgetStyle(null)).isEqualTo(StopwatchWidgetStyle.CARD)
    }

    @Test
    fun `an unknown name parses to Card`() {
        assertThat(parseStopwatchWidgetStyle("Nonexistent")).isEqualTo(StopwatchWidgetStyle.CARD)
    }

    @Test
    fun `each stopwatch style's own name round-trips`() {
        StopwatchWidgetStyle.entries.forEach { style ->
            assertThat(parseStopwatchWidgetStyle(style.name)).isEqualTo(style)
        }
    }
}
