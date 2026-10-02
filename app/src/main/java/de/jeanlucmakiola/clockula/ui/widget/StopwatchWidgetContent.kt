package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.widget.StopwatchWidgetModel
import de.jeanlucmakiola.clockula.domain.widget.StopwatchWidgetStyle
import de.jeanlucmakiola.clockula.domain.widget.parseStopwatchWidgetStyle
import de.jeanlucmakiola.clockula.widget.WIDGET_STOPWATCH_STYLE_KEY
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.stopwatch.receiver.StopwatchActionReceiver
import kotlinx.coroutines.flow.map
import de.jeanlucmakiola.clockula.widget.di.WidgetEntryPoint
import de.jeanlucmakiola.clockula.domain.widget.StopwatchWidgetPresenter
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState

/**
 * Reads this instance's style, the stopwatch run and its laps reactively,
 * then renders [StopwatchWidgetContent]. Collected *inside* the composition:
 * `update()` on a still-live session (one lives ~45s) only recomposes, so a
 * value read once before `provideContent` would keep showing what was true
 * when the session started — the `initial` value only makes the first frame
 * right.
 */
@Composable
fun StopwatchWidgetRoot(entryPoint: WidgetEntryPoint, initialRun: StopwatchRun, initialLapCount: Int) {
    val style = parseStopwatchWidgetStyle(currentState<Preferences>()[WIDGET_STOPWATCH_STYLE_KEY])
    val repository = entryPoint.stopwatchRepository()
    val run by remember { repository.run() }.collectAsState(initial = initialRun)
    val lapCount by remember { repository.laps().map { it.size } }.collectAsState(initial = initialLapCount)
    // The same instant the model is resolved at, so the chronometer's base
    // is exactly `now - elapsed`.
    val elapsedRealtime = remember(run, lapCount) { entryPoint.elapsedRealtimeClock().elapsedRealtime() }
    val model = remember(run, lapCount) { StopwatchWidgetPresenter.present(run, elapsedRealtime, lapCount) }
    StopwatchWidgetContent(model, elapsedRealtime.inWholeMilliseconds, style)
}

/**
 * The stopwatch widget's content, given an already-resolved [model], in
 * [style]: [CardFace] or, for every other style, [ShapeFace]. No 1s ticker —
 * a running readout is the platform chronometer, based at
 * [elapsedRealtimeNow] (the `SystemClock.elapsedRealtime()` millis the model
 * was resolved at).
 */
@Composable
fun StopwatchWidgetContent(model: StopwatchWidgetModel, elapsedRealtimeNow: Long, style: StopwatchWidgetStyle) {
    when (style) {
        StopwatchWidgetStyle.CARD -> CardFace(model, elapsedRealtimeNow)
        StopwatchWidgetStyle.CIRCLE -> ShapeFace(model, elapsedRealtimeNow, R.drawable.widget_bg_circle, ROUND_INSET)
        StopwatchWidgetStyle.COOKIE -> ShapeFace(model, elapsedRealtimeNow, R.drawable.widget_shape_cookie, ROUND_INSET)
        StopwatchWidgetStyle.SUNNY -> ShapeFace(model, elapsedRealtimeNow, R.drawable.widget_shape_sunny, ROUND_INSET)
        StopwatchWidgetStyle.SQUARE -> ShapeFace(model, elapsedRealtimeNow, R.drawable.widget_shape_square, SQUARE_INSET)
    }
}

/**
 * The card: the readout as large as the widget allows, a wide pill for
 * start/pause and a round lap/reset beside it. Below [WIDE_BELOW_HEIGHT] the
 * controls move beside the readout instead of under it.
 */
@Composable
private fun CardFace(model: StopwatchWidgetModel, elapsedRealtimeNow: Long) {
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

/** Under this height the controls sit beside the readout. */
private const val WIDE_BELOW_HEIGHT = 120f

/**
 * A [shape] floating on the home screen, like the analog faces, holding the
 * readout. Start/pause is a button of its own overlapping the shape's
 * lower-left edge — a rounded square to start or resume that rounds into a
 * circle while it runs — and, once the stopwatch has run, lap (while running)
 * and reset share a tertiary pill at its upper right. Both are pulled in from
 * the square's corners by [inset] (a fraction of its side), so they straddle
 * the shape's edge rather than float clear of it. Everything is a fraction of
 * the square the widget fits, so the face scales as one piece.
 */
@Composable
private fun ShapeFace(model: StopwatchWidgetModel, elapsedRealtimeNow: Long, @DrawableRes shape: Int, inset: Float) {
    val context = LocalContext.current
    val size = LocalSize.current
    val side = minOf(size.width, size.height)
    val s = side.value
    val running = model.mode == StopwatchState.RUNNING
    // The shape leaves the square's corners free, and the buttons sit there.
    val body = s * 0.84f
    val readoutChars = maxOf(5, ClockFormat.elapsed(model.elapsed).length)
    // Fits the shape's inner ~62% — Sunny's and Cookie's lobes cut in deeper than a circle's edge.
    val timeSize = minOf(s * 0.17f, body * 0.62f / (readoutChars * 0.6f))
    val button = s * 0.28f
    val action = s * 0.2f

    CenteredSquare(side = side, onClick = actionStartActivity(showStopwatchIntent(context))) {
        Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = GlanceModifier
                    .size(body.dp)
                    .background(ImageProvider(shape), colorFilter = ColorFilter.tint(GlanceTheme.colors.primaryContainer)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Readout(context, model, elapsedRealtimeNow, timeSize, onShape = true)
                if (model.lapCount > 0) {
                    Text(
                        text = context.getString(R.string.widget_stopwatch_laps, model.lapCount),
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = fittedSp(context, (s * 0.065f).coerceAtLeast(10f)),
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        Box(modifier = GlanceModifier.fillMaxSize().padding((s * inset).dp), contentAlignment = Alignment.BottomStart) {
            ShapedIcon(
                icon = if (running) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
                contentDescription = context.getString(startPauseLabel(model.mode)),
                width = button.dp,
                height = button.dp,
                container = GlanceTheme.colors.primary,
                content = GlanceTheme.colors.onPrimary,
                shape = if (running) R.drawable.widget_bg_circle else R.drawable.widget_shape_square,
                iconFraction = 0.4f,
                onClick = actionSendBroadcast(
                    actionIntent(context, if (running) StopwatchIntents.ACTION_PAUSE else StopwatchIntents.ACTION_RESUME),
                ),
            )
        }
        if (model.mode != StopwatchState.IDLE) {
            Box(modifier = GlanceModifier.fillMaxSize().padding((s * inset).dp), contentAlignment = Alignment.TopEnd) {
                Row(
                    modifier = GlanceModifier
                        .padding(horizontal = (action * 0.15f).dp)
                        .background(ImageProvider(R.drawable.widget_bg_pill), colorFilter = ColorFilter.tint(GlanceTheme.colors.tertiaryContainer)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (running) {
                        PillAction(R.drawable.widget_ic_flag, context.getString(R.string.stopwatch_lap), action, StopwatchIntents.ACTION_LAP)
                    }
                    PillAction(R.drawable.widget_ic_replay, context.getString(R.string.stopwatch_reset), action, StopwatchIntents.ACTION_RESET)
                }
            }
        }
    }
}

/**
 * [ShapeFace]'s control insets. A round shape's edge on the diagonal is ~0.2
 * of the side in from the square's corner, so its controls come in further
 * than the Square's, whose rounded corner nearly fills the square's own.
 */
private const val ROUND_INSET = 0.065f
private const val SQUARE_INSET = 0.025f

/** One of [ShapeFace]'s pill actions: a bare glyph on the pill's own colour, its whole [size] the touch target. */
@Composable
private fun PillAction(@DrawableRes icon: Int, description: String, size: Float, action: String) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier
            .size(size.dp)
            .clickable(actionSendBroadcast(actionIntent(context, action))),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            modifier = GlanceModifier.size((size * 0.5f).dp),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onTertiaryContainer),
        )
    }
}

/** [onShape]: the readout sits on [ShapeFace]'s primary-container shape rather than the card's surface. */
@Composable
private fun Readout(context: Context, model: StopwatchWidgetModel, elapsedRealtimeNow: Long, sizeDp: Float, onShape: Boolean = false) {
    if (model.mode == StopwatchState.RUNNING) {
        WidgetChronometer(
            layoutRes = if (onShape) R.layout.widget_chronometer_on_primary else R.layout.widget_chronometer,
            viewId = if (onShape) R.id.widget_chronometer_on_primary else R.id.widget_chronometer,
            base = elapsedRealtimeNow - model.elapsed.inWholeMilliseconds,
            countDown = false,
            textSizeDp = sizeDp,
        )
    } else {
        WidgetReadout(
            text = ClockFormat.elapsed(model.elapsed),
            textSizeDp = sizeDp,
            colorRes = when {
                onShape -> R.color.widget_on_primary_container
                model.mode == StopwatchState.IDLE -> R.color.widget_on_surface_variant
                else -> R.color.widget_on_surface
            },
        )
    }
}

private fun startPauseLabel(mode: StopwatchState): Int = when (mode) {
    StopwatchState.IDLE -> R.string.stopwatch_start
    StopwatchState.RUNNING -> R.string.stopwatch_pause
    StopwatchState.PAUSED -> R.string.stopwatch_resume
}

/** A wide primary pill (start/pause) and, once the stopwatch has run, a round lap/reset beside it. */
@Composable
private fun Controls(context: Context, model: StopwatchWidgetModel, button: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val running = model.mode == StopwatchState.RUNNING
        ShapedIcon(
            icon = if (running) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
            contentDescription = context.getString(startPauseLabel(model.mode)),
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
