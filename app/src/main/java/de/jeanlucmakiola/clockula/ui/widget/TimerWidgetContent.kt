package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.widget.TimerWidgetItem
import de.jeanlucmakiola.clockula.domain.widget.TimerWidgetModel
import de.jeanlucmakiola.clockula.interop.InteropIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.timer.receiver.TimerActionReceiver
import de.jeanlucmakiola.clockula.widget.di.WidgetEntryPoint
import de.jeanlucmakiola.clockula.domain.widget.TimerWidgetPresenter
import de.jeanlucmakiola.clockula.domain.Timer
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState

/**
 * Reads the timers reactively, then renders [TimerWidgetContent].
 * Collected *inside* the composition: `update()` on a still-live session (one
 * lives ~45s) only recomposes, so a value read once before `provideContent`
 * would keep showing what was true when the session started — the
 * `initial` value only makes the first frame right.
 */
@Composable
fun TimerWidgetRoot(entryPoint: WidgetEntryPoint, initial: List<Timer>) {
    val timers by remember { entryPoint.timerRepository().timers() }.collectAsState(initial = initial)
    val elapsedRealtime = remember(timers) { entryPoint.elapsedRealtimeClock().elapsedRealtime() }
    val model = remember(timers) {
        TimerWidgetPresenter.present(timers = timers, elapsedRealtime = elapsedRealtime, wallClock = entryPoint.wallClock().now())
    }
    TimerWidgetContent(model, elapsedRealtime.inWholeMilliseconds)
}

/** Below this a row's readout and buttons get too small to read or hit, so fewer rows show. */
private const val MIN_ROW_HEIGHT = 56f

/**
 * The timer widget's content, given an already-resolved [model]. No 1s
 * ticker — a running row's countdown is the platform chronometer (as
 * `TimerNotifications.kt`), based at [elapsedRealtimeNow], the
 * `SystemClock.elapsedRealtime()` millis the model was resolved at.
 */
@Composable
fun TimerWidgetContent(model: TimerWidgetModel, elapsedRealtimeNow: Long) {
    val context = LocalContext.current
    val size = LocalSize.current
    val w = size.width.value
    val h = size.height.value
    val pad = (minOf(w, h) * 0.1f).coerceIn(10f, 18f)
    val innerW = w - 2 * pad
    val innerH = h - 2 * pad

    WidgetCard(onClick = actionStartActivity(showTimersOrComposeIntent(context, model))) {
        if (model.items.isEmpty()) {
            NewTimer(context, innerW, innerH)
        } else if (model.items.size == 1 && h >= STACK_FROM_HEIGHT) {
            SingleTimer(context, model.items.single(), elapsedRealtimeNow, innerW, innerH, pad)
        } else {
            val visible = model.items.take((innerH / MIN_ROW_HEIGHT).toInt().coerceAtLeast(1))
            val rowGap = pad * 0.5f
            val rowH = (innerH - rowGap * (visible.size - 1)) / visible.size
            Column(modifier = GlanceModifier.fillMaxSize().padding(pad.dp), verticalAlignment = Alignment.CenterVertically) {
                visible.forEachIndexed { index, item ->
                    if (index > 0) Spacer(GlanceModifier.height(rowGap.dp))
                    TimerRow(context, item, elapsedRealtimeNow, innerW, rowH)
                }
            }
        }
    }
}

/** From this height a lone timer gets the stopwatch's layout — a big readout over its buttons — instead of a row. */
private const val STACK_FROM_HEIGHT = 120f

/** One timer on a tall card: label, a readout as large as fits, and its buttons under it. */
@Composable
private fun SingleTimer(context: Context, item: TimerWidgetItem, elapsedRealtimeNow: Long, innerW: Float, innerH: Float, pad: Float) {
    val button = (innerH * 0.3f).coerceIn(32f, 64f)
    val gap = button * 0.3f
    val hasLabel = item.label.isNotBlank()
    val label = (button * 0.3f).coerceIn(11f, 16f)
    val labelH = if (hasLabel) label * 1.5f else 0f
    val readout = staticReadout(context, item)
    val chars = if (item.mode == TimerMode.RUNNING) maxOf(5, readout.length) else readout.length
    val timeSize = minOf((innerH * 0.94f - button - gap - labelH) / 1.2f, innerW / (chars * 0.6f)).coerceAtLeast(14f)
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(pad.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasLabel) {
            Text(
                text = item.label,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = fittedSp(context, label), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
        Readout(context, item, elapsedRealtimeNow, timeSize)
        Spacer(GlanceModifier.height(gap.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { Buttons(context, item, button) }
    }
}

/** The idle state: a Cookie "+" that, like the whole card, opens a new timer. */
@Composable
private fun NewTimer(context: Context, innerW: Float, innerH: Float) {
    val wide = innerW >= innerH * 1.6f
    val badge = (if (wide) innerH else minOf(innerW, innerH) * 0.62f).coerceAtMost(96f)
    val text = context.getString(R.string.widget_timer_new)
    val textStyle = TextStyle(
        color = GlanceTheme.colors.onSurface,
        fontSize = fittedSp(context, (badge * 0.26f).coerceIn(12f, 22f)),
        fontWeight = FontWeight.Medium,
    )
    val icon = @Composable {
        ShapedIcon(
            icon = R.drawable.widget_ic_add,
            contentDescription = null,
            width = badge.dp,
            height = badge.dp,
            container = GlanceTheme.colors.primaryContainer,
            content = GlanceTheme.colors.onPrimaryContainer,
            shape = R.drawable.widget_shape_cookie,
        )
    }
    if (wide) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(GlanceModifier.width((badge * 0.22f).dp))
            Text(text, style = textStyle, maxLines = 1)
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            icon()
            Spacer(GlanceModifier.height((badge * 0.12f).dp))
            Text(text, style = textStyle, maxLines = 1)
        }
    }
}

@Composable
private fun TimerRow(context: Context, item: TimerWidgetItem, elapsedRealtimeNow: Long, rowW: Float, rowH: Float) {
    val button = minOf(rowH * 0.8f, rowW * 0.2f, 60f).coerceAtLeast(28f)
    val buttonGap = button * 0.18f
    val buttons = if (item.mode == TimerMode.EXPIRED) 1 else 2
    val textW = rowW - buttons * button - (buttons - 1) * buttonGap - button * 0.25f
    val hasLabel = item.label.isNotBlank()
    val readout = staticReadout(context, item)
    // A running countdown's chronometer reads "01:02", never shorter.
    val chars = if (item.mode == TimerMode.RUNNING) maxOf(5, readout.length) else readout.length
    val timeSize = minOf(rowH * (if (hasLabel) 0.5f else 0.62f), textW / (chars * 0.6f)).coerceAtLeast(14f)
    val labelSize = (timeSize * 0.42f).coerceIn(10f, 16f)

    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            if (hasLabel) {
                Text(
                    text = item.label,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = fittedSp(context, labelSize), fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
            Readout(context, item, elapsedRealtimeNow, timeSize)
        }
        Spacer(GlanceModifier.width((button * 0.25f).dp))
        Buttons(context, item, button)
    }
}

@Composable
private fun Readout(context: Context, item: TimerWidgetItem, elapsedRealtimeNow: Long, timeSize: Float) {
    if (item.mode == TimerMode.RUNNING) {
        WidgetChronometer(
            layoutRes = R.layout.widget_chronometer,
            viewId = R.id.widget_chronometer,
            base = elapsedRealtimeNow + item.remaining.inWholeMilliseconds,
            countDown = true,
            textSizeDp = timeSize,
        )
    } else {
        WidgetReadout(
            text = staticReadout(context, item),
            textSizeDp = timeSize,
            colorRes = if (item.mode == TimerMode.EXPIRED) R.color.widget_tertiary else R.color.widget_on_surface,
        )
    }
}

/** The primary action (pause / play / stop) and, unless expired, reset. Laid out by the caller's `Row`. */
@Composable
private fun Buttons(context: Context, item: TimerWidgetItem, button: Float) {
    val buttonGap = button * 0.18f
    when (item.mode) {
        TimerMode.RUNNING -> PrimaryButton(R.drawable.widget_ic_pause, context.getString(R.string.timer_pause), pauseIntent(context, item.id), button, R.drawable.widget_bg_circle)
        // Expressive shape change: a paused timer's play button is a
        // rounded square, a running one's pause button a circle.
        TimerMode.PAUSED -> PrimaryButton(R.drawable.widget_ic_play, context.getString(R.string.timer_resume), resumeIntent(context, item.id), button, R.drawable.widget_shape_square)
        else -> PrimaryButton(R.drawable.widget_ic_stop, context.getString(R.string.timer_stop), resetIntent(context, item.id), button, R.drawable.widget_shape_square)
    }
    if (item.mode != TimerMode.EXPIRED) {
        Spacer(GlanceModifier.width(buttonGap.dp))
        ShapedIcon(
            icon = R.drawable.widget_ic_replay,
            contentDescription = context.getString(R.string.timer_reset),
            width = button.dp,
            height = button.dp,
            container = GlanceTheme.colors.secondaryContainer,
            content = GlanceTheme.colors.onSecondaryContainer,
            onClick = actionSendBroadcast(resetIntent(context, item.id)),
        )
    }
}

@Composable
private fun PrimaryButton(icon: Int, description: String, intent: Intent, size: Float, shape: Int) {
    ShapedIcon(
        icon = icon,
        contentDescription = description,
        width = size.dp,
        height = size.dp,
        container = GlanceTheme.colors.primary,
        content = GlanceTheme.colors.onPrimary,
        shape = shape,
        onClick = actionSendBroadcast(intent),
    )
}

private fun staticReadout(context: Context, item: TimerWidgetItem): String = when (item.mode) {
    TimerMode.EXPIRED -> context.getString(R.string.widget_timer_expired)
    else -> ClockFormat.countdown(item.remaining)
}

private fun pauseIntent(context: Context, timerId: Long) = timerActionIntent(context, TimerIntents.ACTION_PAUSE, timerId)
private fun resumeIntent(context: Context, timerId: Long) = timerActionIntent(context, TimerIntents.ACTION_RESUME, timerId)
private fun resetIntent(context: Context, timerId: Long) = timerActionIntent(context, TimerIntents.ACTION_RESET, timerId)

internal fun timerActionIntent(context: Context, action: String, timerId: Long): Intent =
    Intent(context, TimerActionReceiver::class.java)
        .setAction(action)
        .putExtra(TimerIntents.EXTRA_TIMER_ID, timerId)

private fun showTimersOrComposeIntent(context: Context, model: TimerWidgetModel): Intent {
    val action = if (model.items.isEmpty()) InteropIntents.ACTION_COMPOSE_TIMER else TimerIntents.ACTION_SHOW_TIMERS
    return Intent(context, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
