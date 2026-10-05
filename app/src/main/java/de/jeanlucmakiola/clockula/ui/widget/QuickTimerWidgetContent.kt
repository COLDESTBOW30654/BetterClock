package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetModel
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetPresenter
import de.jeanlucmakiola.clockula.domain.widget.TimerWidgetItem
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration
import de.jeanlucmakiola.clockula.timer.QuickTimerIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.timer.receiver.QuickTimerReceiver
import de.jeanlucmakiola.clockula.widget.WIDGET_QUICK_TIMER_DURATION_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_QUICK_TIMER_ID_KEY
import de.jeanlucmakiola.clockula.widget.di.WidgetEntryPoint

/**
 * Reads this instance's duration and started-timer id, and the timers
 * themselves, reactively, then renders [QuickTimerWidgetContent]. Collected
 * inside the composition for the reason `TimerWidgetRoot` gives.
 */
@Composable
fun QuickTimerWidgetRoot(entryPoint: WidgetEntryPoint, initial: List<Timer>) {
    val prefs = currentState<Preferences>()
    val duration = parseQuickTimerDuration(prefs[WIDGET_QUICK_TIMER_DURATION_KEY])
    val timerId = prefs[WIDGET_QUICK_TIMER_ID_KEY]
    val timers by remember { entryPoint.timerRepository().timers() }.collectAsState(initial = initial)
    val elapsedRealtime = remember(timers, timerId) { entryPoint.elapsedRealtimeClock().elapsedRealtime() }
    val model = remember(duration, timerId, timers) {
        QuickTimerWidgetPresenter.present(duration, timerId, timers, elapsedRealtime, entryPoint.wallClock().now())
    }
    QuickTimerWidgetContent(model, elapsedRealtime.inWholeMilliseconds)
}

/**
 * The quick-timer widget: a Scallop floating on the home screen, like the
 * analog faces, that is a timer of its own. At rest it is a play glyph over
 * its duration, and tapping it starts a transient timer of that length
 * (`timer/receiver/QuickTimerReceiver.kt`). While that timer is active the
 * Scallop shows its countdown in the same layout, and tapping it again
 * resets (or, once it rings, stops) it — which deletes the timer, so the
 * widget is at rest again. [elapsedRealtimeNow] is the
 * `SystemClock.elapsedRealtime()` millis the model was resolved at, the
 * countdown chronometer's time base.
 */
@Composable
fun QuickTimerWidgetContent(model: QuickTimerWidgetModel, elapsedRealtimeNow: Long) {
    val context = LocalContext.current
    val size = LocalSize.current
    val side = minOf(size.width, size.height)
    val s = side.value
    val active = model.active
    val onClick = if (active == null) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(LocalGlanceId.current)
        actionSendBroadcast(startIntent(context, model, appWidgetId))
    } else {
        // Reset is a transient timer's dismissal: it stops (or stops ringing)
        // and is deleted, so the widget is at rest again.
        actionSendBroadcast(timerActionIntent(context, TimerIntents.ACTION_RESET, active.id))
    }

    CenteredSquare(side = side, onClick = onClick) {
        val shape = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_shape_scallop), colorFilter = ColorFilter.tint(GlanceTheme.colors.primaryContainer))
        if (active == null) {
            AtRest(context, model, s, shape)
        } else {
            Running(context, active, elapsedRealtimeNow, s, shape)
        }
    }
}

/** At rest: a play glyph over the duration it starts. */
@Composable
private fun AtRest(context: Context, model: QuickTimerWidgetModel, s: Float, shape: GlanceModifier) {
    val label = ClockFormat.countdown(model.duration)
    GlyphOverTime(
        icon = R.drawable.widget_ic_play,
        description = context.getString(R.string.widget_quick_timer_start, label),
        s = s,
        shape = shape,
    ) { size -> WidgetReadout(label, size, WidgetRole.ON_PRIMARY_CONTAINER) }
}

/**
 * Its timer active: the same layout as [AtRest] — the glyph says what a tap
 * does now (reset, or stop once it rings), over the live countdown.
 */
@Composable
private fun Running(context: Context, item: TimerWidgetItem, elapsedRealtimeNow: Long, s: Float, shape: GlanceModifier) {
    val expired = item.mode == TimerMode.EXPIRED
    GlyphOverTime(
        icon = if (expired) R.drawable.widget_ic_stop else R.drawable.widget_ic_replay,
        description = context.getString(if (expired) R.string.timer_stop else R.string.timer_reset),
        s = s,
        shape = shape,
    ) { size ->
        if (item.mode == TimerMode.RUNNING) {
            WidgetChronometer(
                layoutRes = R.layout.widget_chronometer_on_primary,
                viewId = R.id.widget_chronometer_on_primary,
                base = elapsedRealtimeNow + item.remaining.inWholeMilliseconds,
                countDown = true,
                textSizeDp = size,
                role = WidgetRole.ON_PRIMARY_CONTAINER,
            )
        } else {
            val text = if (expired) context.getString(R.string.widget_timer_expired) else ClockFormat.countdown(item.remaining)
            // Shrunk to the same width should the word be longer than a time.
            WidgetReadout(text, size * minOf(1f, 5f / text.length), WidgetRole.ON_PRIMARY_CONTAINER)
        }
    }
}

/**
 * The one layout both states share: [icon] over a time readout, sized for
 * five characters ("01:02", what a running chronometer shows) so the readout
 * keeps its size from rest to running and fits the shape's inner ~60%. The
 * duration is capped at 59:59 (`QuickTimerWidgetSettings.MAX`), so a time
 * never needs more.
 */
@Composable
private fun GlyphOverTime(
    icon: Int,
    description: String,
    s: Float,
    shape: GlanceModifier,
    readout: @Composable (sizeDp: Float) -> Unit,
) {
    Column(
        modifier = shape.semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            modifier = GlanceModifier.size((s * 0.26f).dp),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
        )
        readout(minOf(s * 0.2f, s * 0.6f / (5 * 0.6f)))
    }
}

private fun startIntent(context: Context, model: QuickTimerWidgetModel, appWidgetId: Int): Intent =
    Intent(context, QuickTimerReceiver::class.java)
        .setAction(QuickTimerIntents.ACTION_START)
        .putExtra(QuickTimerIntents.EXTRA_DURATION_MILLIS, model.duration.inWholeMilliseconds)
        .putExtra(QuickTimerIntents.EXTRA_APP_WIDGET_ID, appWidgetId)
