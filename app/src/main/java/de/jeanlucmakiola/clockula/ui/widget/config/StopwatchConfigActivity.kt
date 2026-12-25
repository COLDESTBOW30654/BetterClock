package de.jeanlucmakiola.clockula.ui.widget.config

import android.os.SystemClock
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.parseStopwatchWidgetStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.widget.LocalWidgetColors
import de.jeanlucmakiola.clockula.ui.widget.StopwatchWidgetContent
import de.jeanlucmakiola.clockula.widget.StopwatchWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_STOPWATCH_STYLE_KEY
import de.jeanlucmakiola.clockula.widget.setWidgetColors
import de.jeanlucmakiola.clockula.widget.widgetColors
import de.jeanlucmakiola.floret.components.Position
import kotlin.time.Duration.Companion.seconds

/**
 * The stopwatch widget's configuration: its style and its colours
 * ([WidgetColorsSection]), under a live preview, saved together on OK — the
 * shape of [ClockWidgetConfigActivity].
 */
@AndroidEntryPoint
class StopwatchConfigActivity : WidgetConfigActivity() {

    @Composable
    override fun Content() {
        // `null` until read: see `ClockWidgetConfigActivity`.
        var style by remember { mutableStateOf<StopwatchWidgetStyle?>(null) }
        var colors by remember { mutableStateOf<WidgetColors?>(null) }
        LaunchedEffect(glanceId) {
            val state = getAppWidgetState(this@StopwatchConfigActivity, PreferencesGlanceStateDefinition, glanceId)
            style = parseStopwatchWidgetStyle(state[WIDGET_STOPWATCH_STYLE_KEY])
            colors = state.widgetColors()
        }
        val currentStyle = style ?: return
        val currentColors = colors ?: return
        StopwatchConfigScreen(
            style = currentStyle,
            onStyleChange = { style = it },
            colors = currentColors,
            onColorsChange = { colors = it },
            onSave = {
                save {
                    updateAppWidgetState(this@StopwatchConfigActivity, glanceId) { prefs ->
                        prefs[WIDGET_STOPWATCH_STYLE_KEY] = currentStyle.name
                        prefs.setWidgetColors(currentColors)
                    }
                    StopwatchWidget().update(this@StopwatchConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        )
    }
}

@Composable
private fun StopwatchConfigScreen(
    style: StopwatchWidgetStyle,
    onStyleChange: (StopwatchWidgetStyle) -> Unit,
    colors: WidgetColors,
    onColorsChange: (WidgetColors) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showStylePicker by remember { mutableStateOf(false) }

    WidgetSettingsScreen(
        title = stringResource(R.string.widget_stopwatch_config_title),
        onSave = onSave,
        onDismiss = onDismiss,
        preview = { StopwatchStylePreview(style, colors) },
    ) {
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.widget_config_style),
                summary = stringResource(stopwatchStyleLabel(style)),
                position = Position.Alone,
                showArrow = true,
                onClick = { showStylePicker = true },
            )
        }
        WidgetColorsSection(colors = colors, onColorsChange = onColorsChange)
    }

    if (showStylePicker) {
        WidgetStylePicker(
            title = stringResource(R.string.widget_config_style),
            options = StopwatchWidgetStyle.entries,
            selected = style,
            label = { stringResource(stopwatchStyleLabel(it)) },
            preview = { StopwatchStylePreview(it, colors) },
            onSelect = onStyleChange,
            onDismiss = { showStylePicker = false },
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
private fun StopwatchStylePreview(style: StopwatchWidgetStyle, colors: WidgetColors) {
    val context = LocalContext.current
    val size = if (style == StopwatchWidgetStyle.CARD) CardPreviewSize else ShapePreviewSize
    val views by produceState<RemoteViews?>(initialValue = null, style, colors) {
        val now = SystemClock.elapsedRealtime()
        value = GlanceRemoteViews().compose(context, size) {
            CompositionLocalProvider(LocalWidgetColors provides colors) {
                StopwatchWidgetContent(PreviewModel, now, style)
            }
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
