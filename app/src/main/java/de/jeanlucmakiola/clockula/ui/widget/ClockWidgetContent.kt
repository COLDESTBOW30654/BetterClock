package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.zones.ZoneNames
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetPresenter
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockSettings
import de.jeanlucmakiola.clockula.ui.shell.ShellNavigation
import de.jeanlucmakiola.clockula.widget.WIDGET_DIGITAL_STYLE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_DATE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_SHOW_WORLD_CLOCKS_KEY
import de.jeanlucmakiola.clockula.widget.di.WidgetEntryPoint
import de.jeanlucmakiola.clockula.widget.parseDigitalClockSettings
import kotlinx.coroutines.flow.first

/** One resolved world clock for the digital widget: the zone id a `TextClock` ticks against, with its already-resolved city name. */
data class ClockWidgetCity(val zoneId: String, val cityName: String)

/** The world clocks the digital widget shows, resolved to city names — shared by the widget and its config preview. */
internal suspend fun widgetCities(worldClocks: WorldClockRepository, zoneNames: ZoneNames): List<ClockWidgetCity> =
    ClockWidgetPresenter.present(worldClocks.worldClocks().first()).map { clock ->
        ClockWidgetCity(
            zoneId = clock.zoneId,
            cityName = clock.label?.takeIf(String::isNotBlank) ?: zoneNames.cityOf(clock.zoneId) ?: clock.zoneId,
        )
    }

/**
 * Reads this widget instance's own state — reactively, so a config-screen
 * save that lands on a still-live Glance session (see `widget/ClockWidget.kt`)
 * recomposes with the new values instead of the ones the session started
 * with — then renders [ClockWidgetContent].
 */
@Composable
fun ClockWidgetRoot(entryPoint: WidgetEntryPoint) {
    val prefs = currentState<Preferences>()
    val settings = parseDigitalClockSettings(
        style = prefs[WIDGET_DIGITAL_STYLE_KEY],
        showDate = prefs[WIDGET_SHOW_DATE_KEY],
        showWorldClocks = prefs[WIDGET_SHOW_WORLD_CLOCKS_KEY],
    )
    val showWorldClocks = settings.showWorldClocks
    val cities by produceState(initialValue = emptyList<ClockWidgetCity>(), showWorldClocks) {
        value = if (showWorldClocks) widgetCities(entryPoint.worldClockRepository(), entryPoint.zoneNames()) else emptyList()
    }

    ClockWidgetContent(cities = cities, settings = settings)
}

/**
 * The digital widget's content: [settings]' face ([digitalClockViews]) at
 * the widget's live size. Like the analog widget, the face draws its own
 * container (a card, pills, or a shape) and takes its colours from the
 * `widget_*` palette resources, so it follows the launcher's day/night and
 * the wallpaper by itself.
 */
@Composable
fun ClockWidgetContent(cities: List<ClockWidgetCity>, settings: DigitalClockSettings) {
    val context = LocalContext.current
    val size = LocalSize.current
    Box(modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(showWorldClockIntent(context)))) {
        AndroidRemoteViews(
            remoteViews = digitalClockViews(context, settings, cities, size.width.value, size.height.value),
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

private fun showWorldClockIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(ShellNavigation.ACTION_SHOW_WORLD_CLOCK)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
