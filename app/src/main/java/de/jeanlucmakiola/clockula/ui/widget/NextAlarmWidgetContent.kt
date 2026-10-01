package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.text.Text
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetModel
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

/** The next-alarm widget's content, given an already-resolved [model]. */
@Composable
fun NextAlarmWidgetContent(model: NextAlarmWidgetModel) {
    val context = LocalContext.current
    GlanceTheme(WidgetDefaults.Colors) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(WidgetDefaults.CornerRadius)
                .padding(WidgetDefaults.ContentPadding)
                .clickable(actionStartActivity(showAlarmsIntent(context))),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (!model.hasAlarm) {
                Text(
                    text = context.getString(R.string.widget_next_alarm_empty),
                    style = bodyStyle(GlanceTheme.colors.onSurfaceVariant),
                )
            } else {
                Column {
                    Text(dayLabel(context, model), style = captionStyle(GlanceTheme.colors.onSurfaceVariant))
                    Text(timeLabel(context, model), style = timeStyle(GlanceTheme.colors.onSurface))
                    if (model.label.isNotBlank()) {
                        Text(model.label, style = bodyStyle(GlanceTheme.colors.onSurfaceVariant))
                    }
                }
            }
        }
    }
}

private fun showAlarmsIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(AlarmIntents.ACTION_SHOW_ALARMS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun timeLabel(context: Context, model: NextAlarmWidgetModel): String {
    val time = LocalTime.of(model.hour, model.minute)
    val formatter = if (DateFormat.is24HourFormat(context)) {
        DateTimeFormatter.ofPattern("HH:mm")
    } else {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    }
    return formatter.format(time)
}

private fun dayLabel(context: Context, model: NextAlarmWidgetModel): String = when {
    model.isToday -> context.getString(R.string.widget_next_alarm_today)
    model.dayOfWeek != null -> model.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())
    else -> ""
}

private fun timeStyle(color: ColorProvider) =
    TextStyle(color = color, fontSize = WidgetDefaults.PrimaryTextSize, fontWeight = FontWeight.Medium)

private fun bodyStyle(color: ColorProvider) = TextStyle(color = color, fontSize = WidgetDefaults.BodyTextSize)

private fun captionStyle(color: ColorProvider) = TextStyle(color = color, fontSize = WidgetDefaults.CaptionTextSize)
