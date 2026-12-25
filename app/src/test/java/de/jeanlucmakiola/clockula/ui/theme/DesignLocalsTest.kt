package de.jeanlucmakiola.clockula.ui.theme

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import org.junit.jupiter.api.Test

class DesignLocalsTest {

    @Test
    fun `liquid glass requires API 33 or newer`() {
        assertThat(isLiquidGlassSupported(32)).isFalse()
        assertThat(isLiquidGlassSupported(33)).isTrue()
        assertThat(isLiquidGlassSupported(36)).isTrue()
    }

    @Test
    fun `liquid glass activates only for MIUIX on API 33+ when enabled`() {
        assertThat(resolveLiquidGlass(DesignStyle.MIUIX, enabled = true, sdkInt = 33)).isTrue()
        assertThat(resolveLiquidGlass(DesignStyle.MIUIX, enabled = false, sdkInt = 33)).isFalse()
        assertThat(resolveLiquidGlass(DesignStyle.MIUIX, enabled = true, sdkInt = 32)).isFalse()
        assertThat(resolveLiquidGlass(DesignStyle.MD3, enabled = true, sdkInt = 33)).isFalse()
    }
}
