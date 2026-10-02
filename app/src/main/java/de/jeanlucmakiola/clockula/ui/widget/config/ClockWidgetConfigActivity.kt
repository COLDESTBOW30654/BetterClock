package de.jeanlucmakiola.clockula.ui.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.zones.ZoneNames
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockSettings
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockStyle
import de.jeanlucmakiola.clockula.domain.widget.showsWorldClocks
import de.jeanlucmakiola.clockula.ui.theme.ClockulaTheme
import de.jeanlucmakiola.clockula.ui.widget.ClockWidgetCity
import de.jeanlucmakiola.clockula.ui.widget.digitalClockViews
import de.jeanlucmakiola.clockula.ui.widget.widgetCities
import de.jeanlucmakiola.clockula.widget.ClockWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_DIGITAL_STYLE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_DATE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_WORLD_CLOCKS_KEY
import de.jeanlucmakiola.clockula.widget.parseDigitalClockSettings
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Picks the digital widget instance's style and the two switches. Runs when
 * the widget is placed (below API 31, or whenever the launcher doesn't honour
 * `configuration_optional`) and again from "Edit widget".
 */
@AndroidEntryPoint
class ClockWidgetConfigActivity : ComponentActivity() {

    @Inject lateinit var settingsPrefs: SettingsPrefs
    @Inject lateinit var worldClockRepository: WorldClockRepository
    @Inject lateinit var zoneNames: ZoneNames

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Backing out cancels the placement, as the framework expects.
        setResult(RESULT_CANCELED, resultIntent(appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // A stale id (the widget removed meanwhile) or one that isn't ours
        // throws here; there is nothing to configure, so just close.
        val glanceId = runCatching { GlanceAppWidgetManager(this).getGlanceIdBy(appWidgetId) }.getOrNull()
        if (glanceId == null) {
            finish()
            return
        }
        enableEdgeToEdge()

        setContent {
            val appearance by settingsPrefs.appearance.collectAsState(initial = Appearance())
            var settings by remember { mutableStateOf(DigitalClockSettings()) }
            val cities by produceState(initialValue = emptyList<ClockWidgetCity>()) {
                value = widgetCities(worldClockRepository, zoneNames)
            }
            LaunchedEffect(glanceId) {
                val state = getAppWidgetState(this@ClockWidgetConfigActivity, PreferencesGlanceStateDefinition, glanceId)
                settings = parseDigitalClockSettings(
                    style = state[WIDGET_DIGITAL_STYLE_KEY],
                    showDate = state[WIDGET_SHOW_DATE_KEY],
                    showWorldClocks = state[WIDGET_SHOW_WORLD_CLOCKS_KEY],
                )
            }
            val darkTheme = appearance.themeMode.isDark(isSystemInDarkTheme())
            ClockulaTheme(darkTheme = darkTheme, dynamicColor = appearance.dynamicColor) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {}
                ClockWidgetConfigScreen(
                    settings = settings,
                    cities = cities,
                    onSettingsChange = { settings = it },
                    onSave = {
                        lifecycleScope.launch {
                            updateAppWidgetState(this@ClockWidgetConfigActivity, glanceId) { prefs ->
                                prefs[WIDGET_DIGITAL_STYLE_KEY] = settings.style.name
                                prefs[WIDGET_SHOW_DATE_KEY] = settings.showDate
                                prefs[WIDGET_SHOW_WORLD_CLOCKS_KEY] = settings.showWorldClocks
                            }
                            ClockWidget().update(this@ClockWidgetConfigActivity, glanceId)
                            setResult(RESULT_OK, resultIntent(appWidgetId))
                            finish()
                        }
                    },
                    onDismiss = { finish() },
                )
            }
        }
    }

    private fun resultIntent(appWidgetId: Int) =
        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
}

@Composable
private fun ClockWidgetConfigScreen(
    settings: DigitalClockSettings,
    cities: List<ClockWidgetCity>,
    onSettingsChange: (DigitalClockSettings) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showStylePicker by remember { mutableStateOf(false) }
    val showsWorldClocks = settings.style.showsWorldClocks

    FullScreenPicker(
        title = stringResource(R.string.widget_config_title),
        onDismiss = onDismiss,
        actions = {
            TextButton(onClick = onSave) { Text(stringResource(android.R.string.ok)) }
        },
    ) {
        // The widget as it will look, live, above the settings that change it.
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            DigitalStylePreview(settings, cities)
        }
        GroupedRow(
            title = stringResource(R.string.widget_config_style),
            summary = stringResource(digitalStyleLabel(settings.style)),
            position = Position.Top,
            onClick = { showStylePicker = true },
        )
        GroupedRow(
            title = stringResource(R.string.widget_config_show_date),
            position = if (showsWorldClocks) Position.Middle else Position.Bottom,
            trailing = { Switch(checked = settings.showDate, onCheckedChange = { onSettingsChange(settings.copy(showDate = it)) }) },
            onClick = { onSettingsChange(settings.copy(showDate = !settings.showDate)) },
        )
        // Only the card faces have room for world clocks.
        if (showsWorldClocks) {
            GroupedRow(
                title = stringResource(R.string.widget_config_show_world_clocks),
                summary = stringResource(R.string.widget_config_show_world_clocks_hint),
                position = Position.Bottom,
                trailing = { Switch(checked = settings.showWorldClocks, onCheckedChange = { onSettingsChange(settings.copy(showWorldClocks = it)) }) },
                onClick = { onSettingsChange(settings.copy(showWorldClocks = !settings.showWorldClocks)) },
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showStylePicker) {
        WidgetStylePicker(
            title = stringResource(R.string.widget_config_style),
            options = DigitalClockStyle.entries,
            selected = settings.style,
            label = { stringResource(digitalStyleLabel(it)) },
            preview = { style -> DigitalStylePreview(settings.copy(style = style), cities) },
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
private fun DigitalStylePreview(settings: DigitalClockSettings, cities: List<ClockWidgetCity>) {
    val context = LocalContext.current
    val views = remember(settings, cities) {
        digitalClockViews(context, settings, cities, PreviewWidth.value, PreviewHeight.value)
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
