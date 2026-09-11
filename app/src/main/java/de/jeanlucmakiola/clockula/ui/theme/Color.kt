package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Seed color anchoring the entire palette. A muted sage, completing the family's
 * colour cycle: Calendula's cool slate ([0xFF5C6B7A]) and Agendula's warm mauve
 * ([0xFF7A5C6B]) are the same three bytes rotated, and this is the third
 * rotation.
 *
 * The byte rotation is not a coincidence of notation — it is exactly a 120° hue
 * rotation. The three seeds sit at 210°, 330° and 90° at identical saturation
 * and lightness, so the family reads as one palette turned, not three colours
 * picked. The cycle closes at three; a fourth app needs a different idea.
 */
val ClockulaSeed: Color = Color(0xFF6B7A5C)

/**
 * Fallback light scheme for devices without dynamic color (API < 31) or when the
 * user disables it. Dynamic color (API 31+) is the real path; these are
 * Agendula's hand-picked approximation with its hue rotated the same 120°, so
 * the siblings' schemes stay structurally identical rather than independently
 * eyeballed.
 */
val ClockulaLightFallback = lightColorScheme(
    primary = Color(0xFF5C6A4E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8F6D9),
    onPrimaryContainer = Color(0xFF1D2A10),
    secondary = Color(0xFF627055),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFFCFEFB),
    onBackground = Color(0xFF1C1F1A),
    surface = Color(0xFFFCFEFB),
    onSurface = Color(0xFF1C1F1A),
)

val ClockulaDarkFallback = darkColorScheme(
    primary = Color(0xFFCEE2BA),
    onPrimary = Color(0xFF334025),
    primaryContainer = Color(0xFF4A583B),
    onPrimaryContainer = Color(0xFFE8F6D9),
    secondary = Color(0xFFCAD8BC),
    onSecondary = Color(0xFF313A28),
    background = Color(0xFF141611),
    onBackground = Color(0xFFE4E9E0),
    surface = Color(0xFF141611),
    onSurface = Color(0xFFE4E9E0),
)
