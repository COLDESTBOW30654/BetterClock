package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.widget.setWidgetColors
import de.jeanlucmakiola.clockula.widget.widgetColors

/**
 * The config screen of a widget whose only settings are its colours
 * ([WidgetColorsSection]) — the next-alarm and timer widgets, which had none
 * before. Both are `configuration_optional`, so placing one never stops here.
 */
abstract class WidgetColorsConfigActivity : WidgetConfigActivity() {

    @get:StringRes
    protected abstract val titleRes: Int

    /** A fresh instance of the widget, to redraw the configured one straight after saving. */
    protected abstract fun widget(): GlanceAppWidget

    @Composable
    override fun Content() {
        // `null` until read, so neither an early save nor a late load can
        // write defaults over what the user has (as `ClockWidgetConfigActivity`).
        var colors by remember { mutableStateOf<WidgetColors?>(null) }
        LaunchedEffect(glanceId) {
            colors = getAppWidgetState(this@WidgetColorsConfigActivity, PreferencesGlanceStateDefinition, glanceId).widgetColors()
        }
        val current = colors ?: return
        WidgetSettingsScreen(
            title = stringResource(titleRes),
            onSave = {
                save {
                    updateAppWidgetState(this@WidgetColorsConfigActivity, glanceId) { prefs -> prefs.setWidgetColors(current) }
                    widget().update(this@WidgetColorsConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        ) {
            WidgetColorsSection(colors = current, onColorsChange = { colors = it }, gapAbove = false)
        }
    }
}
