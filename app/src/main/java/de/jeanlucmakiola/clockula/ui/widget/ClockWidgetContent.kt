package de.jeanlucmakiola.clockula.ui.widget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.currentState
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.zones.ZoneNames
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetPresenter
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetTapTarget
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockSettings
import de.jeanlucmakiola.clockula.domain.widget.parseClockWidgetTapTarget
import de.jeanlucmakiola.clockula.widget.WIDGET_DIGITAL_STYLE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_DATE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_WORLD_CLOCKS_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_TAP_TARGET_KEY
import de.jeanlucmakiola.clockula.widget.di.WidgetEntryPoint
import de.jeanlucmakiola.clockula.widget.parseDigitalClockSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One resolved world clock for the digital widget: the zone id a `TextClock` ticks against, with its already-resolved city name. */
data class ClockWidgetCity(val zoneId: String, val cityName: String)

/** The world clocks the digital widget shows, resolved to city names, as they change. */
internal fun widgetCitiesFlow(worldClocks: WorldClockRepository, zoneNames: ZoneNames): Flow<List<ClockWidgetCity>> =
    worldClocks.worldClocks().map { clocks ->
        ClockWidgetPresenter.present(clocks).map { clock ->
            ClockWidgetCity(
                zoneId = clock.zoneId,
                cityName = clock.label?.takeIf(String::isNotBlank) ?: zoneNames.cityOf(clock.zoneId) ?: clock.zoneId,
            )
        }
    }

/** [widgetCitiesFlow]'s current value — for the config preview and a session's first frame. */
internal suspend fun widgetCities(worldClocks: WorldClockRepository, zoneNames: ZoneNames): List<ClockWidgetCity> =
    widgetCitiesFlow(worldClocks, zoneNames).first()

/**
 * Reads this widget instance's own state and the world clocks — both
 * reactively, so a config-screen save or a world-clock edit that lands on a
 * still-live Glance session (see `widget/ClockWidget.kt`) recomposes with the
 * new values instead of the ones the session started with — then renders
 * [ClockWidgetContent]. [initialCities] only makes the first frame right.
 */
@Composable
fun ClockWidgetRoot(entryPoint: WidgetEntryPoint, initialCities: List<ClockWidgetCity>) {
    val prefs = currentState<Preferences>()
    val settings = parseDigitalClockSettings(
        style = prefs[WIDGET_DIGITAL_STYLE_KEY],
        showDate = prefs[WIDGET_SHOW_DATE_KEY],
        showWorldClocks = prefs[WIDGET_SHOW_WORLD_CLOCKS_KEY],
    )
    val cities by remember { widgetCitiesFlow(entryPoint.worldClockRepository(), entryPoint.zoneNames()) }
        .collectAsState(initial = initialCities)

    ClockWidgetContent(
        cities = if (settings.showWorldClocks) cities else emptyList(),
        settings = settings,
        tapTarget = parseClockWidgetTapTarget(prefs[WIDGET_TAP_TARGET_KEY]),
    )
}

/**
 * The digital widget's content: [settings]' face ([digitalClockViews]) at
 * the widget's live size. Like the analog widget, the face draws its own
 * container (a card, pills, or a shape) and takes its colours from the
 * `widget_*` palette resources, so it follows the launcher's day/night and
 * the wallpaper by itself — unless the instance's [LocalWidgetColors] say
 * otherwise. A tap opens [tapTarget]'s tab.
 */
@Composable
fun ClockWidgetContent(cities: List<ClockWidgetCity>, settings: DigitalClockSettings, tapTarget: ClockWidgetTapTarget) {
    val context = LocalContext.current
    val size = LocalSize.current
    Box(modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(clockTapIntent(context, tapTarget)))) {
        AndroidRemoteViews(
            remoteViews = digitalClockViews(context, settings, cities, size.width.value, size.height.value, LocalWidgetColors.current),
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}
