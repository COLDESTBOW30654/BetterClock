package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class KeypadSizingTest {

    /** What the grid actually takes up at [sizing]: three keys across, four down. */
    private fun width(sizing: KeypadSizing): Dp = sizing.keySize * 3 + sizing.keyGap * 2

    private fun height(sizing: KeypadSizing): Dp = sizing.keySize * 4 + sizing.keyGap * 3

    @Test
    fun `a normal phone keeps the large keypad`() {
        val sizing = keypadSizing(maxWidth = 379.dp, maxHeight = 520.dp)

        assertThat(sizing.keySize).isEqualTo(TimersDefaults.KeypadKeySizeLarge)
        assertThat(sizing.keyGap).isEqualTo(TimersDefaults.KeypadKeyGapLarge)
        assertThat(sizing.fits).isTrue()
    }

    @Test
    fun `a huge box never grows the keys past the large size`() {
        val sizing = keypadSizing(maxWidth = 1200.dp, maxHeight = 1600.dp)

        assertThat(sizing.keySize).isEqualTo(TimersDefaults.KeypadKeySizeLarge)
    }

    @Test
    fun `a short box shrinks the keypad to fill its height exactly`() {
        val sizing = keypadSizing(maxWidth = 379.dp, maxHeight = 300.dp)

        assertThat(sizing.keySize).isLessThan(TimersDefaults.KeypadKeySizeLarge)
        assertThat(height(sizing).value).isWithin(0.01f).of(300f)
        assertThat(sizing.fits).isTrue()
    }

    @Test
    fun `a narrow box shrinks the keypad to its width`() {
        val sizing = keypadSizing(maxWidth = 200.dp, maxHeight = 800.dp)

        assertThat(width(sizing).value).isWithin(0.01f).of(200f)
        assertThat(height(sizing)).isLessThan(800.dp)
    }

    @Test
    fun `a shrunk keypad keeps the large one's proportions`() {
        val sizing = keypadSizing(maxWidth = 379.dp, maxHeight = 300.dp)

        val ratio = sizing.keyGap / sizing.keySize
        val largeRatio = TimersDefaults.KeypadKeyGapLarge / TimersDefaults.KeypadKeySizeLarge
        assertThat(ratio).isWithin(0.0001f).of(largeRatio)
    }

    @Test
    fun `a box too short for the minimum keeps minimum keys and says it does not fit`() {
        val sizing = keypadSizing(maxWidth = 379.dp, maxHeight = 120.dp)

        assertThat(sizing.keySize).isEqualTo(TimersDefaults.KeypadKeySizeMin)
        assertThat(sizing.fits).isFalse()
    }

    @Test
    fun `exactly the minimum still fits`() {
        val min = TimersDefaults.KeypadKeySizeMin
        val gap = min * (TimersDefaults.KeypadKeyGapLarge / TimersDefaults.KeypadKeySizeLarge)
        val sizing = keypadSizing(maxWidth = 379.dp, maxHeight = min * 4 + gap * 3 + 0.01.dp)

        assertThat(sizing.fits).isTrue()
    }
}
