package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetModel
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import de.jeanlucmakiola.clockula.widget.di.WidgetEntryPoint
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetPresenter
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingAlarm
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState

/**
 * Reads the upcoming alarms reactively, then renders [NextAlarmWidgetContent].
 * Collected *inside* the composition: `update()` on a still-live session (one
 * lives ~45s) only recomposes, so a value read once before `provideContent`
 * would keep showing what was true when the session started — the
 * `initial` value only makes the first frame right.
 */
@Composable
fun NextAlarmWidgetRoot(entryPoint: WidgetEntryPoint, initial: List<UpcomingAlarm>) {
    val upcoming by remember { entryPoint.alarmEngine().upcoming() }.collectAsState(initial = initial)
    val model = remember(upcoming) {
        NextAlarmWidgetPresenter.present(upcoming = upcoming, now = entryPoint.wallClock().now(), zone = entryPoint.zoneProvider().current())
    }
    NextAlarmWidgetContent(model)
}

/**
 * The next-alarm widget's content, given an already-resolved [model]: a
 * Cookie badge carrying the alarm glyph, then the day, the time — the
 * largest thing on it — and the label, all sized from the widget's live size.
 */
@Composable
fun NextAlarmWidgetContent(model: NextAlarmWidgetModel) {
    val context = LocalContext.current
    val size = LocalSize.current
    val w = size.width.value
    val h = size.height.value
    val pad = (minOf(w, h) * 0.14f).coerceIn(10f, 22f)
    val innerH = h - 2 * pad
    val innerW = w - 2 * pad
    // The badge takes the card's height, but never more than a third of
    // its width, so a narrow widget keeps room for the time.
    val badge = minOf(innerH, innerW * 0.34f).coerceAtMost(96f)
    val gap = badge * 0.22f
    val textW = innerW - badge - gap

    WidgetCard(onClick = actionStartActivity(showAlarmsIntent(context)), contentAlignment = Alignment.CenterStart) {
        Row(modifier = GlanceModifier.padding(pad.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(
                icon = if (model.hasAlarm) R.drawable.widget_ic_alarm else R.drawable.widget_ic_alarm_off,
                contentDescription = null,
                width = badge.dp,
                height = badge.dp,
                container = if (model.hasAlarm) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.secondaryContainer,
                content = if (model.hasAlarm) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSecondaryContainer,
                shape = R.drawable.widget_shape_cookie,
                iconFraction = 0.48f,
            )
            Spacer(GlanceModifier.width(gap.dp))
            if (!model.hasAlarm) {
                Text(
                    text = context.getString(R.string.widget_next_alarm_empty),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = fittedSp(context, minOf(innerH * 0.26f, textW / 7f).coerceIn(11f, 20f)),
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 2,
                )
            } else {
                val time = timeLabel(context, model)
                val hasLabel = model.label.isNotBlank()
                // Caption + time (+ label) stacked in the badge's height;
                // the time's width is about 0.62em per character.
                val lines = if (hasLabel) 2.1f else 1.65f
                val timeSize = minOf(innerH / lines, textW / (time.length * 0.62f)).coerceAtLeast(14f)
                val caption = (timeSize * 0.36f).coerceIn(11f, 18f)
                Column {
                    Text(
                        text = dayLabel(context, model),
                        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = fittedSp(context, caption), fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                    Text(
                        text = time,
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = fittedSp(context, timeSize), fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                    if (hasLabel) {
                        Text(
                            text = model.label,
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = fittedSp(context, caption)),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun showAlarmsIntent(context: Context): Intent = openAppIntent(context, AlarmIntents.ACTION_SHOW_ALARMS)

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
    model.date != null -> currentLocale(context).let { locale ->
        // The year only when it is not this one, as the alarm list does.
        val skeleton = if (model.dateNeedsYear) "yEEEMMMd" else "EEEMMMd"
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(model.date)
    }
    model.dayOfWeek != null -> model.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())
    else -> ""
}
