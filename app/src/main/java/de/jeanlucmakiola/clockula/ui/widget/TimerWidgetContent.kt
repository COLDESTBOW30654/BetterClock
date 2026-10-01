package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.text.Text
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.widget.TimerWidgetItem
import de.jeanlucmakiola.clockula.domain.widget.TimerWidgetModel
import de.jeanlucmakiola.clockula.interop.InteropIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.timer.receiver.TimerActionReceiver
import de.jeanlucmakiola.clockula.MainActivity

/** The timer widget's content, given an already-resolved [model]. No 1s ticker — a running row's countdown is the platform chronometer (as `TimerNotifications.kt`). */
@Composable
fun TimerWidgetContent(model: TimerWidgetModel) {
    val context = LocalContext.current
    GlanceTheme(WidgetDefaults.Colors) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(WidgetDefaults.CornerRadius)
                .padding(WidgetDefaults.ContentPadding)
                .clickable(actionStartActivity(showTimersOrComposeIntent(context, model))),
        ) {
            if (model.items.isEmpty()) {
                Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = context.getString(R.string.widget_timer_new),
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Medium),
                    )
                }
            } else {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    model.items.forEachIndexed { index, item ->
                        if (index > 0) Spacer(modifier = GlanceModifier.height(WidgetDefaults.ContentPadding))
                        TimerRow(context, item)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerRow(context: Context, item: TimerWidgetItem) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            if (item.label.isNotBlank()) {
                Text(item.label, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = WidgetDefaults.BodyTextSize))
            }
            TimerReadout(context, item)
        }
        TimerActions(context, item)
    }
}

@Composable
private fun TimerReadout(context: Context, item: TimerWidgetItem) {
    val endsAt = item.endsAtWallClock
    if (item.mode == TimerMode.RUNNING && endsAt != null) {
        val views = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
            setChronometer(R.id.widget_chronometer, endsAt.toEpochMilliseconds(), null, true)
            setChronometerCountDown(R.id.widget_chronometer, true)
        }
        AndroidRemoteViews(remoteViews = views)
    } else {
        Text(text = staticReadout(context, item), style = timeStyle(GlanceTheme.colors.onSurface))
    }
}

private fun staticReadout(context: Context, item: TimerWidgetItem): String = when (item.mode) {
    TimerMode.EXPIRED -> context.getString(R.string.widget_timer_expired)
    else -> ClockFormat.countdown(item.remaining)
}

@Composable
private fun TimerActions(context: Context, item: TimerWidgetItem) {
    Row {
        when (item.mode) {
            TimerMode.RUNNING -> ActionButton(context.getString(R.string.timer_pause), pauseIntent(context, item.id))
            TimerMode.PAUSED -> ActionButton(context.getString(R.string.timer_resume), resumeIntent(context, item.id))
            else -> Unit
        }
        ActionButton(
            text = if (item.mode == TimerMode.EXPIRED) {
                context.getString(R.string.timer_stop)
            } else {
                context.getString(R.string.timer_reset)
            },
            intent = resetIntent(context, item.id),
        )
    }
}

@Composable
private fun ActionButton(text: String, intent: Intent) {
    Text(
        text = text,
        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = WidgetDefaults.BodyTextSize),
        modifier = GlanceModifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clickable(actionSendBroadcast(intent)),
    )
}

private fun pauseIntent(context: Context, timerId: Long) = timerActionIntent(context, TimerIntents.ACTION_PAUSE, timerId)
private fun resumeIntent(context: Context, timerId: Long) = timerActionIntent(context, TimerIntents.ACTION_RESUME, timerId)
private fun resetIntent(context: Context, timerId: Long) = timerActionIntent(context, TimerIntents.ACTION_RESET, timerId)

private fun timerActionIntent(context: Context, action: String, timerId: Long): Intent =
    Intent(context, TimerActionReceiver::class.java)
        .setAction(action)
        .putExtra(TimerIntents.EXTRA_TIMER_ID, timerId)

private fun showTimersOrComposeIntent(context: Context, model: TimerWidgetModel): Intent {
    val action = if (model.items.isEmpty()) InteropIntents.ACTION_COMPOSE_TIMER else TimerIntents.ACTION_SHOW_TIMERS
    return Intent(context, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

private fun timeStyle(color: ColorProvider) =
    TextStyle(color = color, fontSize = WidgetDefaults.PrimaryTextSize, fontWeight = FontWeight.Medium)
