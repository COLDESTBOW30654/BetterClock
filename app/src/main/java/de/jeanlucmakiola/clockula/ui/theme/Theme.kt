package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import de.jeanlucmakiola.floret.identity.FloretExpressiveTheme

/**
 * Clockula's theme: the family's [FloretExpressiveTheme] machinery (dynamic
 * colour on API 31+, system light/dark, the standard motion scheme) fed with
 * Clockula's own identity — its seed-derived fallback schemes
 * ([ClockulaLightFallback] / [ClockulaDarkFallback]) and [ClockulaTypography].
 * The mechanics live in floret-kit; the look stays here.
 */
@Composable
fun ClockulaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    FloretExpressiveTheme(
        lightScheme = ClockulaLightFallback,
        darkScheme = ClockulaDarkFallback,
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        typography = ClockulaTypography,
        content = content,
    )
}
