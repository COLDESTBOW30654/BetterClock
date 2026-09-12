package de.jeanlucmakiola.clockula.ui.alarms

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * A per-alarm setting is ternary: absent, or a stored choice that happens to be
 * `false` or `0`. Nothing may collapse the two (M5 D16).
 */
class AlarmOverridesTest {

    @Test
    fun `an absent override shows the default and says so`() {
        val override = AlarmOverrides.of(stored = null, default = 10)

        assertThat(override).isEqualTo(OverrideValue(10, inherited = true))
    }

    @Test
    fun `a stored value wins over the default`() {
        val override = AlarmOverrides.of(stored = 7, default = 10)

        assertThat(override).isEqualTo(OverrideValue(7, inherited = false))
    }

    @Test
    fun `a stored false is a choice, not an absence`() {
        val override = AlarmOverrides.of(stored = false, default = true)

        assertThat(override).isEqualTo(OverrideValue(false, inherited = false))
    }

    @Test
    fun `a stored zero is a choice, not an absence`() {
        val override = AlarmOverrides.of(stored = 0, default = 3)

        assertThat(override).isEqualTo(OverrideValue(0, inherited = false))
    }
}
