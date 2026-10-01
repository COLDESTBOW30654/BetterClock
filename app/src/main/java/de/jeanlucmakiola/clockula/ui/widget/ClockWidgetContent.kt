package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.text.Text
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.TextStyle
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.shell.ShellNavigation

/** One resolved world clock for the clock widget: the zone id a `TextClock` ticks against, with its already-resolved city name. */
data class ClockWidgetCity(val zoneId: String, val cityName: String)

/**
 * The clock widget's content. Responsive by size (`LocalSize.current`), read
 * here rather than via `SizeMode.Responsive` so the `GlanceAppWidget` subclass
 * in `widget/` never needs a Compose-namespace `DpSize` import
 * (`ArchitectureRulesTest`'s "Compose stays inside ui/" rule).
 */
@Composable
fun ClockWidgetContent(cities: List<ClockWidgetCity>) {
    val context = LocalContext.current
    val size = LocalSize.current
    val showDate = size.width >= MEDIUM_WIDTH
    val showCities = size.width >= LARGE_WIDTH && cities.isNotEmpty()

    GlanceTheme(WidgetDefaults.Colors) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(WidgetDefaults.CornerRadius)
                .padding(WidgetDefaults.ContentPadding)
                .clickable(actionStartActivity(showWorldClockIntent(context))),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column {
                TextClockRow(context, zoneId = null)
                if (showDate) {
                    Text(todayLabel(), style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = WidgetDefaults.BodyTextSize))
                }
                if (showCities) {
                    cities.forEach { city ->
                        Text(city.cityName, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = WidgetDefaults.CaptionTextSize))
                        TextClockRow(context, zoneId = city.zoneId)
                    }
                }
            }
        }
    }
}

/** [zoneId] null means the device's own zone — a plain `TextClock` with no timezone override. */
@Composable
private fun TextClockRow(context: Context, zoneId: String?) {
    val views = RemoteViews(context.packageName, R.layout.widget_text_clock).apply {
        if (zoneId != null) setString(R.id.widget_text_clock, "setTimeZone", zoneId)
    }
    AndroidRemoteViews(remoteViews = views)
}

/** A plain `java.time` date string — no `android.icu`, this is not a localised zone name (`data/zones/` owns that). */
private fun todayLabel(): String =
    java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))

private fun showWorldClockIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(ShellNavigation.ACTION_SHOW_WORLD_CLOCK)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private val MEDIUM_WIDTH = Dp(180f)
private val LARGE_WIDTH = Dp(250f)
