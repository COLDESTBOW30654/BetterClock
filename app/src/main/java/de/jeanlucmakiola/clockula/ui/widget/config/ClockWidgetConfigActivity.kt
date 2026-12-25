package de.jeanlucmakiola.clockula.ui.widget.config

import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.zones.ZoneNames
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetTapTarget
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockSettings
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockStyle
import de.jeanlucmakiola.clockula.domain.widget.parseClockWidgetTapTarget
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.showsWorldClocks
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.widget.ClockWidgetCity
import de.jeanlucmakiola.clockula.ui.widget.digitalClockViews
import de.jeanlucmakiola.clockula.ui.widget.widgetCities
import de.jeanlucmakiola.clockula.widget.ClockWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_DIGITAL_STYLE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_DATE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_WORLD_CLOCKS_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_TAP_TARGET_KEY
import de.jeanlucmakiola.clockula.widget.parseDigitalClockSettings
import de.jeanlucmakiola.clockula.widget.setWidgetColors
import de.jeanlucmakiola.clockula.widget.widgetColors
import de.jeanlucmakiola.floret.components.Position
import javax.inject.Inject

/** Picks the digital widget instance's style, the two switches, the tab a tap opens, and its colours. */
@AndroidEntryPoint
class ClockWidgetConfigActivity : WidgetConfigActivity() {

    @Inject lateinit var worldClockRepository: WorldClockRepository
    @Inject lateinit var zoneNames: ZoneNames

    @Composable
    override fun Content() {
        // `null` until this instance's stored settings are read: the screen
        // (and its OK) only appears then, so neither an early save nor a
        // late load can write defaults over what the user has.
        var settings by remember { mutableStateOf<DigitalClockSettings?>(null) }
        var tapTarget by remember { mutableStateOf(ClockWidgetTapTarget.ALARMS) }
        var colors by remember { mutableStateOf<WidgetColors?>(null) }
        val cities by produceState(initialValue = emptyList<ClockWidgetCity>()) {
            value = widgetCities(worldClockRepository, zoneNames)
        }
        LaunchedEffect(glanceId) {
            val state = getAppWidgetState(this@ClockWidgetConfigActivity, PreferencesGlanceStateDefinition, glanceId)
            tapTarget = parseClockWidgetTapTarget(state[WIDGET_TAP_TARGET_KEY])
            settings = parseDigitalClockSettings(
                style = state[WIDGET_DIGITAL_STYLE_KEY],
                showDate = state[WIDGET_SHOW_DATE_KEY],
                showWorldClocks = state[WIDGET_SHOW_WORLD_CLOCKS_KEY],
            )
            colors = state.widgetColors()
        }
        val current = settings ?: return
        val currentColors = colors ?: return
        ClockWidgetConfigScreen(
            settings = current,
            cities = cities,
            onSettingsChange = { settings = it },
            tapTarget = tapTarget,
            onTapTargetChange = { tapTarget = it },
            colors = currentColors,
            onColorsChange = { colors = it },
            onSave = {
                save {
                    updateAppWidgetState(this@ClockWidgetConfigActivity, glanceId) { prefs ->
                        prefs[WIDGET_DIGITAL_STYLE_KEY] = current.style.name
                        prefs[WIDGET_SHOW_DATE_KEY] = current.showDate
                        prefs[WIDGET_SHOW_WORLD_CLOCKS_KEY] = current.showWorldClocks
                        prefs[WIDGET_TAP_TARGET_KEY] = tapTarget.name
                        prefs.setWidgetColors(currentColors)
                    }
                    ClockWidget().update(this@ClockWidgetConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        )
    }
}

@Composable
private fun ClockWidgetConfigScreen(
    settings: DigitalClockSettings,
    cities: List<ClockWidgetCity>,
    onSettingsChange: (DigitalClockSettings) -> Unit,
    tapTarget: ClockWidgetTapTarget,
    onTapTargetChange: (ClockWidgetTapTarget) -> Unit,
    colors: WidgetColors,
    onColorsChange: (WidgetColors) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showStylePicker by remember { mutableStateOf(false) }
    val showsWorldClocks = settings.style.showsWorldClocks

    AdaptiveFullScreenPicker(
        title = stringResource(R.string.widget_config_title),
        onDismiss = onDismiss,
        actions = {
            AdaptiveTextButton(
                text = stringResource(android.R.string.ok),
                onClick = onSave,
                primary = true,
            )
        },
    ) {
        // The widget as it will look, live, above the settings that change it.
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            DigitalStylePreview(settings, cities, colors)
        }
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.widget_config_style),
                summary = stringResource(digitalStyleLabel(settings.style)),
                position = Position.Top,
                showArrow = true,
                onClick = { showStylePicker = true },
            )
            AdaptiveSwitchRow(
                title = stringResource(R.string.widget_config_show_date),
                checked = settings.showDate,
                onCheckedChange = { onSettingsChange(settings.copy(showDate = it)) },
                position = if (showsWorldClocks) Position.Middle else Position.Bottom,
            )
            // Only the card faces have room for world clocks.
            if (showsWorldClocks) {
                AdaptiveSwitchRow(
                    title = stringResource(R.string.widget_config_show_world_clocks),
                    summary = stringResource(R.string.widget_config_show_world_clocks_hint),
                    checked = settings.showWorldClocks,
                    onCheckedChange = { onSettingsChange(settings.copy(showWorldClocks = it)) },
                    position = Position.Bottom,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AdaptiveGroupCard {
            TapTargetRow(target = tapTarget, position = Position.Alone, onTargetChange = onTapTargetChange)
        }
        WidgetColorsSection(colors = colors, onColorsChange = onColorsChange, available = WidgetDynamicColorAvailable)
        Spacer(Modifier.height(24.dp))
    }

    if (showStylePicker) {
        WidgetStylePicker(
            title = stringResource(R.string.widget_config_style),
            options = DigitalClockStyle.entries,
            selected = settings.style,
            label = { stringResource(digitalStyleLabel(it)) },
            preview = { style -> DigitalStylePreview(settings.copy(style = style), cities, colors) },
            onSelect = { onSettingsChange(settings.copy(style = it)) },
            onDismiss = { showStylePicker = false },
        )
    }
}

internal fun digitalStyleLabel(style: DigitalClockStyle): Int = when (style) {
    DigitalClockStyle.REGULAR -> R.string.clock_face_regular
    DigitalClockStyle.LIGHT -> R.string.clock_face_light
    DigitalClockStyle.BOLD -> R.string.clock_face_bold
    DigitalClockStyle.PILL -> R.string.clock_face_pill
    DigitalClockStyle.STACKED -> R.string.clock_face_stacked
}

/**
 * The real widget face, not a redrawing: inflates [digitalClockViews] — the
 * same `RemoteViews` the placed widget renders — in-app, so the `TextClock`s
 * tick and the layout, sizes and colours match exactly.
 */
@Composable
private fun DigitalStylePreview(settings: DigitalClockSettings, cities: List<ClockWidgetCity>, colors: WidgetColors) {
    val context = LocalContext.current
    val views = remember(settings, cities, colors) {
        digitalClockViews(context, settings, cities, PreviewWidth.value, PreviewHeight.value, colors)
    }
    AndroidView(
        factory = { FrameLayout(it) },
        update = { frame ->
            frame.removeAllViews()
            frame.addView(views.apply(frame.context, frame))
        },
        modifier = Modifier.size(PreviewWidth, PreviewHeight),
    )
}

/** About a 3x2 widget: wide enough for the card faces, tall enough for a city or two. */
private val PreviewWidth = 260.dp
private val PreviewHeight = 160.dp
