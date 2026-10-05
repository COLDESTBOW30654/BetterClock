package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class WidgetColorsTest {

    @Test
    fun `nothing stored is today's look`() {
        assertThat(parseWidgetColors(null, null)).isEqualTo(WidgetColors(WidgetColorTheme.SYSTEM, wallpaperColors = true))
    }

    @Test
    fun `an unknown theme name falls back to System`() {
        assertThat(parseWidgetColors("Sepia", false)).isEqualTo(WidgetColors(WidgetColorTheme.SYSTEM, wallpaperColors = false))
    }

    @Test
    fun `each theme's own name round-trips`() {
        WidgetColorTheme.entries.forEach { theme ->
            assertThat(parseWidgetColors(theme.name, true).theme).isEqualTo(theme)
        }
    }

    @Test
    fun `the defaults leave the palette to the launcher on every API level`() {
        assertThat(WidgetColors().paletteMode(dynamicAvailable = true)).isEqualTo(WidgetPaletteMode.Launcher)
        assertThat(WidgetColors().paletteMode(dynamicAvailable = false)).isEqualTo(WidgetPaletteMode.Launcher)
    }

    @Test
    fun `wallpaper colours off under System uses the app palette, day and night`() {
        val colors = WidgetColors(WidgetColorTheme.SYSTEM, wallpaperColors = false)
        assertThat(colors.paletteMode(dynamicAvailable = true)).isEqualTo(WidgetPaletteMode.AppDayNight)
    }

    @Test
    fun `without wallpaper colours on the device, the switch changes nothing`() {
        val colors = WidgetColors(WidgetColorTheme.SYSTEM, wallpaperColors = false)
        assertThat(colors.paletteMode(dynamicAvailable = false)).isEqualTo(WidgetPaletteMode.Launcher)
        assertThat(WidgetColors(WidgetColorTheme.DARK, wallpaperColors = true).paletteMode(dynamicAvailable = false))
            .isEqualTo(WidgetPaletteMode.Pinned(dark = true, dynamic = false))
    }

    @Test
    fun `light and dark pin a tone of the chosen palette`() {
        assertThat(WidgetColors(WidgetColorTheme.LIGHT, wallpaperColors = true).paletteMode(dynamicAvailable = true))
            .isEqualTo(WidgetPaletteMode.Pinned(dark = false, dynamic = true))
        assertThat(WidgetColors(WidgetColorTheme.DARK, wallpaperColors = false).paletteMode(dynamicAvailable = true))
            .isEqualTo(WidgetPaletteMode.Pinned(dark = true, dynamic = false))
    }
}
