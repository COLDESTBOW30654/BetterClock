package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import de.jeanlucmakiola.floret.identity.FloretExpressiveTheme
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.isPureBlack

/**
 * Clockula's theme: the family's [FloretExpressiveTheme] machinery (dynamic
 * colour on API 31+, system light/dark, the standard motion scheme) fed with
 * Clockula's own identity — its seed-derived fallback schemes
 * ([ClockulaLightFallback] / [ClockulaDarkFallback]) and [ClockulaTypography].
 * The mechanics live in floret-kit; the look stays here. [pureBlack] is the
 * AMOLED take on the dark theme (`ThemeMode.BLACK`).
 *
 * [compactLayout], [shapedActions] and [reduceMotion] are the family's shared
 * Density, Buttons and Reduce motion choices; [reduceMotion] is the master
 * over motion, alongside the system's Remove animations.
 */
@Composable
fun ClockulaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    pureBlack: Boolean = false,
    compactLayout: Boolean = false,
    shapedActions: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    FloretExpressiveTheme(
        lightScheme = ClockulaLightFallback,
        darkScheme = ClockulaDarkFallback,
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        pureBlack = pureBlack,
        typography = ClockulaTypography,
        compactLayout = compactLayout,
        shapedActions = shapedActions,
        reduceMotion = reduceMotion,
        content = content,
    )
}

/** [ClockulaTheme] with the stored [appearance]'s density, buttons and motion choices. */
@Composable
fun ClockulaTheme(
    appearance: Appearance,
    darkTheme: Boolean,
    dynamicColor: Boolean = appearance.dynamicColor,
    pureBlack: Boolean = darkTheme && appearance.themeMode.isPureBlack,
    content: @Composable () -> Unit,
) = ClockulaTheme(
    darkTheme = darkTheme,
    dynamicColor = dynamicColor,
    pureBlack = pureBlack,
    compactLayout = appearance.layoutFlags().compactLayout,
    shapedActions = appearance.layoutFlags().shapedActions,
    reduceMotion = appearance.layoutFlags().reduceMotion,
    content = content,
)

/** What [ClockulaTheme] hands floret's theme for the shared Density, Buttons and Reduce motion choices. */
internal data class LayoutFlags(val compactLayout: Boolean, val shapedActions: Boolean, val reduceMotion: Boolean)

internal fun Appearance.layoutFlags(): LayoutFlags = LayoutFlags(
    compactLayout = density == LayoutDensity.COMPACT,
    shapedActions = actionStyle == ActionStyle.SHAPES,
    reduceMotion = reduceMotion,
)
