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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.widget.StopwatchWidgetModel
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.stopwatch.receiver.StopwatchActionReceiver
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.map
import de.jeanlucmakiola.clockula.widget.di.WidgetEntryPoint
import de.jeanlucmakiola.clockula.domain.widget.StopwatchWidgetPresenter
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import android.os.SystemClock

/**
 * Reads the stopwatch run and its laps reactively, then renders [StopwatchWidgetContent].
 * Collected *inside* the composition: `update()` on a still-live session (one
 * lives ~45s) only recomposes, so a value read once before `provideContent`
 * would keep showing what was true when the session started — the
 * `initial` value only makes the first frame right.
 */
@Composable
fun StopwatchWidgetRoot(entryPoint: WidgetEntryPoint, initialRun: StopwatchRun, initialLapCount: Int) {
    val repository = entryPoint.stopwatchRepository()
    val run by remember { repository.run() }.collectAsState(initial = initialRun)
    val lapCount by remember { repository.laps().map { it.size } }.collectAsState(initial = initialLapCount)
    // The same instant the model is resolved at, so the chronometer's base
    // is exactly `now - elapsed`.
    val elapsedRealtime = remember(run, lapCount) { SystemClock.elapsedRealtime() }
    val model = remember(run, lapCount) { StopwatchWidgetPresenter.present(run, elapsedRealtime.milliseconds, lapCount) }
    StopwatchWidgetContent(model, elapsedRealtime)
}

/**
 * The stopwatch widget's content, given an already-resolved [model]: the
 * readout as large as the widget allows, a wide pill for start/pause and a
 * round lap/reset beside it. Below [WIDE_BELOW_HEIGHT] the controls move
 * beside the readout instead of under it. No 1s ticker — a running readout
 * is the platform chronometer, based at [elapsedRealtimeNow] (the
 * `SystemClock.elapsedRealtime()` millis the model was resolved at).
 */
@Composable
fun StopwatchWidgetContent(model: StopwatchWidgetModel, elapsedRealtimeNow: Long) {
    val context = LocalContext.current
    val size = LocalSize.current
    val w = size.width.value
    val h = size.height.value
    val pad = (minOf(w, h) * 0.1f).coerceIn(10f, 18f)
    val innerW = w - 2 * pad
    val innerH = h - 2 * pad
    // The chronometer reads "00:00" (or "H:MM:SS"), never shorter.
    val readoutChars = maxOf(5, ClockFormat.elapsed(model.elapsed).length)

    WidgetCard(onClick = actionStartActivity(showStopwatchIntent(context))) {
        if (h < WIDE_BELOW_HEIGHT) {
            val button = (innerH * 0.7f).coerceIn(32f, 60f)
            val controlsW = button * 1.6f + button * 1.18f
            val timeSize = minOf(innerH * 0.62f, (innerW - controlsW) / (readoutChars * 0.6f)).coerceAtLeast(14f)
            Row(modifier = GlanceModifier.fillMaxSize().padding(pad.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Readout(context, model, elapsedRealtimeNow, timeSize)
                }
                Controls(context, model, button)
            }
        } else {
            val button = (innerH * 0.3f).coerceIn(32f, 64f)
            val gap = button * 0.3f
            val caption = (button * 0.3f).coerceIn(11f, 16f)
            // A Glance `Text` line, font padding included, is ~1.5x its size;
            // the readout (no padding) ~1.2x. A little slack keeps rounding
            // from clipping the buttons.
            val captionH = if (model.lapCount > 0) caption * 1.5f else 0f
            val timeSize = minOf((innerH * 0.94f - button - gap - captionH) / 1.2f, innerW / (readoutChars * 0.6f)).coerceAtLeast(14f)
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(pad.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Readout(context, model, elapsedRealtimeNow, timeSize)
                if (model.lapCount > 0) {
                    Text(
                        text = context.getString(R.string.widget_stopwatch_laps, model.lapCount),
                        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = fittedSp(context, caption), fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.height(gap.dp))
                Controls(context, model, button)
            }
        }
    }
}

/** Under this height (one launcher row, give or take) the controls sit beside the readout. */
private const val WIDE_BELOW_HEIGHT = 120f

@Composable
private fun Readout(context: Context, model: StopwatchWidgetModel, elapsedRealtimeNow: Long, sizeDp: Float) {
    if (model.mode == StopwatchState.RUNNING) {
        WidgetChronometer(
            layoutRes = R.layout.widget_chronometer,
            viewId = R.id.widget_chronometer,
            base = elapsedRealtimeNow - model.elapsed.inWholeMilliseconds,
            countDown = false,
            textSizeDp = sizeDp,
        )
    } else {
        WidgetReadout(
            text = ClockFormat.elapsed(model.elapsed),
            textSizeDp = sizeDp,
            colorRes = if (model.mode == StopwatchState.IDLE) R.color.widget_on_surface_variant else R.color.widget_on_surface,
        )
    }
}

/** A wide primary pill (start/pause) and, once the stopwatch has run, a round lap/reset beside it. */
@Composable
private fun Controls(context: Context, model: StopwatchWidgetModel, button: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val running = model.mode == StopwatchState.RUNNING
        ShapedIcon(
            icon = if (running) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
            contentDescription = context.getString(
                when (model.mode) {
                    StopwatchState.IDLE -> R.string.stopwatch_start
                    StopwatchState.RUNNING -> R.string.stopwatch_pause
                    StopwatchState.PAUSED -> R.string.stopwatch_resume
                },
            ),
            width = (button * 1.6f).dp,
            height = button.dp,
            container = GlanceTheme.colors.primary,
            content = GlanceTheme.colors.onPrimary,
            shape = R.drawable.widget_bg_pill,
            onClick = actionSendBroadcast(
                actionIntent(context, if (running) StopwatchIntents.ACTION_PAUSE else StopwatchIntents.ACTION_RESUME),
            ),
        )
        if (model.mode != StopwatchState.IDLE) {
            Spacer(GlanceModifier.width((button * 0.18f).dp))
            ShapedIcon(
                icon = if (running) R.drawable.widget_ic_flag else R.drawable.widget_ic_replay,
                contentDescription = context.getString(if (running) R.string.stopwatch_lap else R.string.stopwatch_reset),
                width = button.dp,
                height = button.dp,
                container = GlanceTheme.colors.secondaryContainer,
                content = GlanceTheme.colors.onSecondaryContainer,
                onClick = actionSendBroadcast(
                    actionIntent(context, if (running) StopwatchIntents.ACTION_LAP else StopwatchIntents.ACTION_RESET),
                ),
            )
        }
    }
}

private fun actionIntent(context: Context, action: String): Intent =
    Intent(context, StopwatchActionReceiver::class.java).setAction(action)

private fun showStopwatchIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(StopwatchIntents.ACTION_SHOW_STOPWATCH)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
