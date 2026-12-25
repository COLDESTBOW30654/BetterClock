package de.jeanlucmakiola.clockula.ui.theme

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class LiquidOpticsTest {

    @Test
    fun `computeDropletOptics preserves subtle lens at rest and ramps to full when pressed`() {
        val rest = LiquidOptics.computeDropletOptics(pressProgress = 0f, reduceMotion = false)
        assertThat(rest.refractionHeightDp).isWithin(0.001f).of(6f)
        assertThat(rest.refractionAmountDp).isWithin(0.001f).of(10f)
        assertThat(rest.highlightAlpha).isWithin(0.001f).of(0.45f)
        assertThat(rest.shadowAlpha).isWithin(0.001f).of(0.18f)
        assertThat(rest.innerShadowRadiusDp).isWithin(0.001f).of(4f)
        assertThat(rest.innerShadowAlpha).isWithin(0.001f).of(0.35f)

        val mid = LiquidOptics.computeDropletOptics(pressProgress = 0.5f, reduceMotion = false)
        assertThat(mid.refractionHeightDp).isWithin(0.001f).of(8f)
        assertThat(mid.refractionAmountDp).isWithin(0.001f).of(12f)
        assertThat(mid.highlightAlpha).isWithin(0.001f).of(0.725f)

        val pressed = LiquidOptics.computeDropletOptics(pressProgress = 1f, reduceMotion = false)
        assertThat(pressed.refractionHeightDp).isWithin(0.001f).of(10f)
        assertThat(pressed.refractionAmountDp).isWithin(0.001f).of(14f)
        assertThat(pressed.highlightAlpha).isWithin(0.001f).of(1f)
        assertThat(pressed.shadowAlpha).isWithin(0.001f).of(1f)
        assertThat(pressed.innerShadowRadiusDp).isWithin(0.001f).of(8f)
        assertThat(pressed.innerShadowAlpha).isWithin(0.001f).of(1f)
    }

    @Test
    fun `computeDropletOptics clamps out-of-range progress and disables lens on reduceMotion`() {
        val below = LiquidOptics.computeDropletOptics(pressProgress = -2f, reduceMotion = false)
        val rest = LiquidOptics.computeDropletOptics(pressProgress = 0f, reduceMotion = false)
        assertThat(below).isEqualTo(rest)

        val above = LiquidOptics.computeDropletOptics(pressProgress = 3f, reduceMotion = false)
        val pressed = LiquidOptics.computeDropletOptics(pressProgress = 1f, reduceMotion = false)
        assertThat(above).isEqualTo(pressed)

        val reduced = LiquidOptics.computeDropletOptics(pressProgress = 1f, reduceMotion = true)
        assertThat(reduced.refractionHeightDp).isEqualTo(0f)
        assertThat(reduced.refractionAmountDp).isEqualTo(0f)
        assertThat(reduced.innerShadowRadiusDp).isEqualTo(0f)
        assertThat(reduced.innerShadowAlpha).isEqualTo(0f)
    }

    @Test
    fun `computeVelocityScale stretches horizontally and clamps extreme velocity`() {
        val reduced = LiquidOptics.computeVelocityScale(1.2f, 1.2f, velocity = 50f, reduceMotion = true)
        assertThat(reduced).isEqualTo(1f to 1f)

        val stationary = LiquidOptics.computeVelocityScale(1.1f, 1.1f, velocity = 0f, reduceMotion = false)
        assertThat(stationary.first).isWithin(0.001f).of(1.1f)
        assertThat(stationary.second).isWithin(0.001f).of(1.1f)

        val fast = LiquidOptics.computeVelocityScale(1f, 1f, velocity = 100f, reduceMotion = false)
        assertThat(fast.first).isWithin(0.001f).of(1f / 0.8f)
        assertThat(fast.second).isWithin(0.001f).of(0.8f)
    }

    @Test
    fun `computePanelOffsetPx handles direction, clamping, zero width, and reduceMotion`() {
        assertThat(LiquidOptics.computePanelOffsetPx(50f, 0f, 12f, reduceMotion = false)).isEqualTo(0f)
        assertThat(LiquidOptics.computePanelOffsetPx(50f, 100f, 12f, reduceMotion = true)).isEqualTo(0f)
        assertThat(LiquidOptics.computePanelOffsetPx(0f, 100f, 12f, reduceMotion = false)).isEqualTo(0f)
        assertThat(LiquidOptics.computePanelOffsetPx(200f, 100f, 12f, reduceMotion = false)).isWithin(0.001f).of(12f)
        assertThat(LiquidOptics.computePanelOffsetPx(-200f, 100f, 12f, reduceMotion = false)).isWithin(0.001f).of(-12f)
        assertThat(LiquidOptics.computePanelOffsetPx(50f, 100f, 12f, reduceMotion = false)).isWithin(0.001f).of(10.5f)
    }
}
