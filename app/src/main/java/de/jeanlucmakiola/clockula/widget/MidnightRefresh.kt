package de.jeanlucmakiola.clockula.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import de.jeanlucmakiola.clockula.widget.di.widgetEntryPoint
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Keeps the widgets that show a date current. The dated analog faces draw
 * today's date into a bitmap hand (`ui/widget/AnalogClockWidgetContent.kt`),
 * and the next-alarm widget says "Today" or names the day, and both only
 * change when the widget is re-rendered — which nothing the app writes does
 * at midnight. So both are redrawn at each local midnight (a non-waking,
 * windowed alarm: a dark screen has no date to show, and a minute's slack
 * lets the platform batch it) and on a clock or zone change
 * (`SystemEventReceiver`).
 *
 * The alarm is delivered to the analog receiver, which redraws its own
 * widgets and hands the next-alarm widget a standard update broadcast.
 */
object MidnightRefresh {

    const val ACTION_REFRESH = "de.jeanlucmakiola.clockula.widget.action.REFRESH_ANALOG_DATE"

    /** Arms the next midnight redraw while any dated widget is placed, and disarms it otherwise. */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = pendingIntent(context)
        if (placedIds(context).isEmpty() && nextAlarmIds(context).isEmpty()) {
            manager.cancel(pendingIntent)
            return
        }
        val entryPoint = widgetEntryPoint(context)
        val zone = entryPoint.zoneProvider().current()
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(entryPoint.wallClock().now().toEpochMilliseconds()), zone)
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        manager.setWindow(AlarmManager.RTC, midnight, WINDOW_MILLIS, pendingIntent)
    }

    /** The placed analog widgets' ids — what an [ACTION_REFRESH] hands to `onUpdate`. */
    fun placedIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, AnalogClockWidgetReceiver::class.java))

    /** Redraws the placed next-alarm widgets the way the platform's own update would. */
    fun updateNextAlarm(context: Context) {
        val ids = nextAlarmIds(context)
        if (ids.isEmpty()) return
        context.sendBroadcast(
            Intent(context, NextAlarmWidgetReceiver::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
        )
    }

    private fun nextAlarmIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, NextAlarmWidgetReceiver::class.java))

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AnalogClockWidgetReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private const val WINDOW_MILLIS = 60_000L
}
