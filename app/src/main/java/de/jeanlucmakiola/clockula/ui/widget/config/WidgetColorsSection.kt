package de.jeanlucmakiola.clockula.ui.widget.config

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.widget.WidgetColorTheme
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveOptionPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.floret.components.Position

/** Android 12+: where wallpaper colours exist at all, and where the plain-`RemoteViews` clock faces can be re-coloured. */
internal val WidgetDynamicColorAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * A widget config screen with settings rather than a single pick: the
 * widget's [preview], if it has one, above its rows, and an OK that [onSave]s
 * them all at once — the shape `ClockWidgetConfigActivity` set.
 */
@Composable
internal fun WidgetSettingsScreen(
    title: String,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    preview: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AdaptiveFullScreenPicker(
        title = title,
        onDismiss = onDismiss,
        actions = {
            AdaptiveTextButton(
                text = stringResource(android.R.string.ok),
                onClick = onSave,
                primary = true,
            )
        },
    ) {
        if (preview != null) {
            // The widget as it will look, live, above the settings that change it.
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                preview()
            }
        }
        content()
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * A widget instance's colours, as the app's own Appearance screen offers
 * them: the theme — follow the system, or pin Light or Dark — and, on
 * Android 12+, whether to take the wallpaper's colours. Its own group, set
 * off from the widget's other settings above it by a gap unless [gapAbove]
 * is off (a screen with nothing else on it).
 *
 * Nothing when not [available]: the analog and digital clocks can only be
 * re-coloured from API 31 (`AnalogClockWidgetContent.kt`, `DigitalFaces.kt`).
 */
@Composable
internal fun WidgetColorsSection(
    colors: WidgetColors,
    onColorsChange: (WidgetColors) -> Unit,
    available: Boolean = true,
    gapAbove: Boolean = true,
) {
    if (!available) return
    if (gapAbove) Spacer(Modifier.height(16.dp))
    var showTheme by rememberSaveable { mutableStateOf(false) }
    val dynamic = WidgetDynamicColorAvailable

    AdaptiveGroupCard {
        AdaptiveRow(
            title = stringResource(R.string.settings_theme),
            summary = widgetThemeLabel(colors.theme),
            position = if (dynamic) Position.Top else Position.Alone,
            showArrow = true,
            onClick = { showTheme = true },
        )
        // Below Android 12 there are no wallpaper colours to switch off.
        if (dynamic) {
            AdaptiveSwitchRow(
                title = stringResource(R.string.settings_dynamic_color),
                summary = stringResource(R.string.settings_dynamic_color_hint),
                checked = colors.wallpaperColors,
                onCheckedChange = { onColorsChange(colors.copy(wallpaperColors = it)) },
                position = Position.Bottom,
            )
        }
    }

    if (showTheme) {
        AdaptiveOptionPicker(
            title = stringResource(R.string.settings_theme),
            options = WidgetColorTheme.entries.toList(),
            selected = colors.theme,
            label = { widgetThemeLabel(it) },
            onSelect = { onColorsChange(colors.copy(theme = it)) },
            onDismiss = { showTheme = false },
        )
    }
}

@Composable
private fun widgetThemeLabel(theme: WidgetColorTheme): String = stringResource(
    when (theme) {
        WidgetColorTheme.SYSTEM -> R.string.settings_theme_system
        WidgetColorTheme.LIGHT -> R.string.settings_theme_light
        WidgetColorTheme.DARK -> R.string.settings_theme_dark
    },
)
