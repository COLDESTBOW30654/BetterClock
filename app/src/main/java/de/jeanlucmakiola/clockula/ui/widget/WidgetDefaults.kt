package de.jeanlucmakiola.clockula.ui.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.color.ColorProviders
import androidx.glance.material3.ColorProviders as glanceM3ColorProviders
import de.jeanlucmakiola.clockula.ui.theme.ClockulaDarkFallback
import de.jeanlucmakiola.clockula.ui.theme.ClockulaLightFallback

/** Shared sizing for the three widgets' content, kept in one place like the app's own theme. */
object WidgetDefaults {
    val CornerRadius: Dp = 24.dp
    val ContentPadding: Dp = 16.dp
    val PrimaryTextSize: TextUnit = 28.sp
    val BodyTextSize: TextUnit = 14.sp
    val CaptionTextSize: TextUnit = 12.sp

    /**
     * [GlanceTheme]'s own M3 bridge: dynamic colour on API 31+, [ClockulaLightFallback]/
     * [ClockulaDarkFallback] otherwise — the same fallback schemes `ui/theme/Theme.kt`
     * uses for ordinary Compose (`docs/PLAN.md` §9).
     */
    val Colors: ColorProviders = glanceM3ColorProviders(
        light = ClockulaLightFallback,
        dark = ClockulaDarkFallback,
    )
}
