package de.jeanlucmakiola.clockula.ui.widget.config

import android.os.SystemClock
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.widget.StopwatchWidgetModel
import de.jeanlucmakiola.clockula.domain.widget.StopwatchWidgetStyle
import de.jeanlucmakiola.clockula.domain.widget.parseStopwatchWidgetStyle
import de.jeanlucmakiola.clockula.ui.widget.StopwatchWidgetContent
import de.jeanlucmakiola.clockula.widget.StopwatchWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_STOPWATCH_STYLE_KEY
import kotlin.time.Duration.Companion.seconds

/**
 * The stopwatch widget's entire configuration: a style pick. Like
 * [AnalogClockConfigActivity], tapping an option saves and finishes
 * immediately.
 */
@AndroidEntryPoint
class StopwatchConfigActivity : WidgetConfigActivity() {

    @Composable
    override fun Content() {
        var style by remember { mutableStateOf(StopwatchWidgetStyle.CARD) }
        LaunchedEffect(glanceId) {
            val state = getAppWidgetState(this@StopwatchConfigActivity, PreferencesGlanceStateDefinition, glanceId)
            style = parseStopwatchWidgetStyle(state[WIDGET_STOPWATCH_STYLE_KEY])
        }
        WidgetStylePicker(
            title = stringResource(R.string.widget_stopwatch_config_title),
            options = StopwatchWidgetStyle.entries,
            selected = style,
            label = { stringResource(stopwatchStyleLabel(it)) },
            preview = { StopwatchStylePreview(it) },
            onSelect = { picked ->
                style = picked
                save {
                    updateAppWidgetState(this@StopwatchConfigActivity, glanceId) { prefs ->
                        prefs[WIDGET_STOPWATCH_STYLE_KEY] = picked.name
                    }
                    StopwatchWidget().update(this@StopwatchConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        )
    }
}

internal fun stopwatchStyleLabel(style: StopwatchWidgetStyle): Int = when (style) {
    StopwatchWidgetStyle.CARD -> R.string.stopwatch_style_card
    StopwatchWidgetStyle.CIRCLE -> R.string.stopwatch_style_circle
    StopwatchWidgetStyle.COOKIE -> R.string.analog_style_cookie
    StopwatchWidgetStyle.SUNNY -> R.string.analog_style_sunny
    StopwatchWidgetStyle.SQUARE -> R.string.analog_style_square
}

/**
 * The real widget face, not a redrawing: [StopwatchWidgetContent] composed to
 * `RemoteViews` by Glance itself and inflated in-app, showing a running
 * stopwatch with laps banked — every control the face has. The chronometer
 * ticks as it would on the home screen.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
private fun StopwatchStylePreview(style: StopwatchWidgetStyle) {
    val context = LocalContext.current
    val size = if (style == StopwatchWidgetStyle.CARD) CardPreviewSize else ShapePreviewSize
    val views by produceState<RemoteViews?>(initialValue = null, style) {
        val now = SystemClock.elapsedRealtime()
        value = GlanceRemoteViews().compose(context, size) {
            StopwatchWidgetContent(PreviewModel, now, style)
        }.remoteViews
    }
    AndroidView(
        // Unlike the analog face, this one carries the widget's own click
        // actions (open the app, start, lap, reset); it must not take touches,
        // or a tap fires them instead of picking the style.
        factory = { ctx ->
            object : FrameLayout(ctx) {
                override fun dispatchTouchEvent(event: MotionEvent): Boolean = false
            }
        },
        update = { frame ->
            frame.removeAllViews()
            views?.let { frame.addView(it.apply(frame.context, frame)) }
        },
        modifier = Modifier.size(size),
    )
}

private val PreviewModel = StopwatchWidgetModel(mode = StopwatchState.RUNNING, elapsed = 83.seconds, lapCount = 2)
private val CardPreviewSize = DpSize(240.dp, 150.dp)
private val ShapePreviewSize = DpSize(180.dp, 180.dp)
