package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ClockulaThemeColorTest {

    @Test
    fun `light fallback overrides baseline purple across tertiary and surface container roles`() {
        val scheme = ClockulaLightFallback
        assertThat(scheme.tertiary).isNotEqualTo(Color(0xFF7D5260))
        assertThat(scheme.primary).isNotEqualTo(Color(0xFF6750A4))
        assertThat(scheme.secondary).isNotEqualTo(Color(0xFF625B71))
        assertThat(scheme.surfaceContainerLowest).isNotEqualTo(scheme.surfaceContainerHighest)
        assertThat(scheme.surfaceContainerLow).isNotEqualTo(scheme.surfaceContainerHigh)
        assertThat(scheme.error).isEqualTo(Color(0xFFBA1A1A))
    }

    @Test
    fun `dark fallback overrides baseline purple across tertiary and surface container roles`() {
        val scheme = ClockulaDarkFallback
        assertThat(scheme.tertiary).isNotEqualTo(Color(0xFFEFB8C8))
        assertThat(scheme.primary).isNotEqualTo(Color(0xFFD0BCFF))
        assertThat(scheme.secondary).isNotEqualTo(Color(0xFFCCC2DC))
        assertThat(scheme.surfaceContainerLowest).isNotEqualTo(scheme.surfaceContainerHighest)
        assertThat(scheme.surfaceContainerLow).isNotEqualTo(scheme.surfaceContainerHigh)
        assertThat(scheme.error).isEqualTo(Color(0xFFFFB4AB))
    }

    @Test
    fun `typography enables tabular figures on standard and emphasized clock readout roles`() {
        val t = ClockulaTypography
        listOf(
            t.displayLarge,
            t.displayMedium,
            t.displaySmall,
            t.headlineLarge,
            t.headlineMedium,
            t.headlineSmall,
            t.titleLarge,
            t.titleMedium,
            t.titleSmall,
            t.displayLargeEmphasized,
            t.displayMediumEmphasized,
            t.displaySmallEmphasized,
            t.headlineLargeEmphasized,
            t.headlineMediumEmphasized,
            t.headlineSmallEmphasized,
            t.titleLargeEmphasized,
            t.titleMediumEmphasized,
            t.titleSmallEmphasized,
        ).forEach { style ->
            assertThat(style.fontFeatureSettings).isEqualTo("tnum")
        }
    }
}
