package de.jeanlucmakiola.clockula.domain.widget

/** A widget instance's light/dark: follow the launcher, or pin one. */
enum class WidgetColorTheme { SYSTEM, LIGHT, DARK }

/**
 * A widget instance's colours, set in its config screen and stored in its
 * own Glance state. The defaults are what every widget did before this was
 * configurable — follow the launcher's light/dark and, on Android 12+, the
 * wallpaper — so an instance with nothing stored looks exactly as it did.
 *
 * There is deliberately no free colour choice: every combination here is
 * one of two tested palettes in one of its two tones, so text always keeps
 * its contrast.
 */
data class WidgetColors(
    val theme: WidgetColorTheme = WidgetColorTheme.SYSTEM,
    val wallpaperColors: Boolean = true,
)

/** Unset or unknown values fall back to [WidgetColors]' defaults. */
fun parseWidgetColors(theme: String?, wallpaperColors: Boolean?): WidgetColors = WidgetColors(
    theme = WidgetColorTheme.entries.firstOrNull { it.name == theme } ?: WidgetColorTheme.SYSTEM,
    wallpaperColors = wallpaperColors ?: true,
)

/** Where a widget's `widget_*` palette colours come from, once its [WidgetColors] meet the device. */
sealed interface WidgetPaletteMode {

    /** The launcher resolves the palette resources against its own day/night and wallpaper — the default look. */
    data object Launcher : WidgetPaletteMode

    /** The app's own palette, with day/night still left to the launcher. */
    data object AppDayNight : WidgetPaletteMode

    /** One tone, [dark] or light, of the wallpaper's palette when [dynamic], else of the app's. */
    data class Pinned(val dark: Boolean, val dynamic: Boolean) : WidgetPaletteMode
}

/**
 * [WidgetColors] resolved for a device: [dynamicAvailable] is Android 12+,
 * where wallpaper colours exist. Below that the launcher's palette already
 * *is* the app's, so "wallpaper colours off" changes nothing there.
 */
fun WidgetColors.paletteMode(dynamicAvailable: Boolean): WidgetPaletteMode {
    val dynamic = wallpaperColors && dynamicAvailable
    return when (theme) {
        WidgetColorTheme.SYSTEM -> if (dynamic || !dynamicAvailable) WidgetPaletteMode.Launcher else WidgetPaletteMode.AppDayNight
        WidgetColorTheme.LIGHT -> WidgetPaletteMode.Pinned(dark = false, dynamic = dynamic)
        WidgetColorTheme.DARK -> WidgetPaletteMode.Pinned(dark = true, dynamic = dynamic)
    }
}
