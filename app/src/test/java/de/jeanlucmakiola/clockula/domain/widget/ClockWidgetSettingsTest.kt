package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ClockWidgetSettingsTest {

    @Test
    fun `null parses to Regular`() {
        assertThat(parseDigitalClockStyle(null)).isEqualTo(DigitalClockStyle.REGULAR)
    }

    @Test
    fun `an unknown name parses to Regular`() {
        assertThat(parseDigitalClockStyle("Nonexistent")).isEqualTo(DigitalClockStyle.REGULAR)
    }

    @Test
    fun `each digital style's own name round-trips`() {
        DigitalClockStyle.entries.forEach { style ->
            assertThat(parseDigitalClockStyle(style.name)).isEqualTo(style)
        }
    }

    @Test
    fun `digital settings default to Regular with the date on and world clocks off`() {
        val settings = DigitalClockSettings()

        assertThat(settings.style).isEqualTo(DigitalClockStyle.REGULAR)
        assertThat(settings.showDate).isTrue()
        assertThat(settings.showWorldClocks).isFalse()
    }

    @Test
    fun `null parses to Round`() {
        assertThat(parseAnalogClockStyle(null)).isEqualTo(AnalogClockStyle.ROUND)
    }

    @Test
    fun `an unknown analog name parses to Round`() {
        assertThat(parseAnalogClockStyle("Nonexistent")).isEqualTo(AnalogClockStyle.ROUND)
    }

    @Test
    fun `each analog style's own name round-trips`() {
        AnalogClockStyle.entries.forEach { style ->
            assertThat(parseAnalogClockStyle(style.name)).isEqualTo(style)
        }
    }

    @Test
    fun `null quick-timer duration parses to the default`() {
        assertThat(parseQuickTimerDuration(null)).isEqualTo(QuickTimerWidgetSettings.DEFAULT)
    }

    @Test
    fun `an out-of-range quick-timer duration parses to the default`() {
        assertThat(parseQuickTimerDuration(0L)).isEqualTo(QuickTimerWidgetSettings.DEFAULT)
    }

    @Test
    fun `a quick-timer duration past 59 59 parses to the default`() {
        assertThat(parseQuickTimerDuration(3_600_000L)).isEqualTo(QuickTimerWidgetSettings.DEFAULT)
    }

    @Test
    fun `the quick-timer options stop at 59 59`() {
        assertThat(QuickTimerWidgetSettings.OPTIONS).isNotEmpty()
        assertThat(QuickTimerWidgetSettings.OPTIONS.all { it <= QuickTimerWidgetSettings.MAX }).isTrue()
    }

    @Test
    fun `an in-range quick-timer duration round-trips`() {
        assertThat(parseQuickTimerDuration(600_000L).inWholeMilliseconds).isEqualTo(600_000L)
    }

    @Test
    fun `a custom quick-timer duration round-trips`() {
        val custom = 7.minutes + 30.seconds
        assertThat(QuickTimerWidgetSettings.isCustom(custom)).isTrue()
        assertThat(parseQuickTimerDuration(custom.inWholeMilliseconds)).isEqualTo(custom)
    }

    @Test
    fun `the quick-timer range is one second to 59 59 inclusive`() {
        assertThat(QuickTimerWidgetSettings.accepts(1.seconds)).isTrue()
        assertThat(QuickTimerWidgetSettings.accepts(59.minutes + 59.seconds)).isTrue()
        assertThat(QuickTimerWidgetSettings.accepts(Duration.ZERO)).isFalse()
        assertThat(QuickTimerWidgetSettings.accepts(1.hours)).isFalse()
    }

    @Test
    fun `a listed quick-timer duration is not custom`() {
        QuickTimerWidgetSettings.OPTIONS.forEach { assertThat(QuickTimerWidgetSettings.isCustom(it)).isFalse() }
    }

    @Test
    fun `typed minutes past 59 that overflow an hour are refused`() {
        // The keypad doesn't clamp minutes: "9999" is 0:99:99, i.e. 1:40:39.
        val entry = TimerDurationEntry("9999")
        assertThat(QuickTimerWidgetSettings.accepts(entry.duration)).isFalse()
        assertThat(QuickTimerWidgetSettings.accepts(TimerDurationEntry("5959").duration)).isTrue()
        // "90" is 0:00:90 — seconds past 59 are fine while the total fits.
        assertThat(QuickTimerWidgetSettings.accepts(TimerDurationEntry("90").duration)).isTrue()
    }
}
