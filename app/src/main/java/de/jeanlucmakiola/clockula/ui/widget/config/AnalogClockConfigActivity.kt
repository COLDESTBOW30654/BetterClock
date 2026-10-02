package de.jeanlucmakiola.clockula.ui.widget.config

import android.widget.FrameLayout
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.widget.AnalogClockStyle
import de.jeanlucmakiola.clockula.domain.widget.parseAnalogClockStyle
import de.jeanlucmakiola.clockula.ui.widget.analogClockViews
import de.jeanlucmakiola.clockula.widget.AnalogClockWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_ANALOG_STYLE_KEY

/**
 * The analog widget's entire configuration: a style pick, nothing else — this
 * activity *is* [WidgetStylePicker]; tapping an option saves and finishes
 * straight away, as the reference picker does (no separate "Save" step).
 */
@AndroidEntryPoint
class AnalogClockConfigActivity : WidgetConfigActivity() {

    @Composable
    override fun Content() {
        var style by remember { mutableStateOf(AnalogClockStyle.ROUND) }
        LaunchedEffect(glanceId) {
            val state = getAppWidgetState(this@AnalogClockConfigActivity, PreferencesGlanceStateDefinition, glanceId)
            style = parseAnalogClockStyle(state[WIDGET_ANALOG_STYLE_KEY])
        }
        WidgetStylePicker(
            title = stringResource(R.string.widget_analog_config_title),
            options = AnalogClockStyle.entries,
            selected = style,
            label = { stringResource(analogStyleLabel(it)) },
            preview = { AnalogStylePreview(it) },
            onSelect = { picked ->
                style = picked
                save {
                    updateAppWidgetState(this@AnalogClockConfigActivity, glanceId) { prefs ->
                        prefs[WIDGET_ANALOG_STYLE_KEY] = picked.name
                    }
                    AnalogClockWidget().update(this@AnalogClockConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        )
    }
}

internal fun analogStyleLabel(style: AnalogClockStyle): Int = when (style) {
    AnalogClockStyle.ROUND -> R.string.analog_style_round
    AnalogClockStyle.NUMERAL -> R.string.analog_style_numeral
    AnalogClockStyle.BADGE -> R.string.analog_style_badge
    AnalogClockStyle.COOKIE -> R.string.analog_style_cookie
    AnalogClockStyle.CLOVER -> R.string.analog_style_clover
    AnalogClockStyle.PETAL -> R.string.analog_style_petal
    AnalogClockStyle.SUNNY -> R.string.analog_style_sunny
    AnalogClockStyle.SQUARE -> R.string.analog_style_square
    AnalogClockStyle.SCALLOP -> R.string.analog_style_scallop
}

/**
 * The real widget face, not a redrawing: inflates [analogClockViews] — the
 * same `RemoteViews` the placed widget renders — in-app, so the `AnalogClock`
 * ticks and the dial, numerals and colours match exactly.
 */
@Composable
private fun AnalogStylePreview(style: AnalogClockStyle) {
    val context = LocalContext.current
    val views = remember(style) { analogClockViews(context, style, PreviewSize.value) }
    AndroidView(
        factory = { FrameLayout(it) },
        update = { frame ->
            frame.removeAllViews()
            frame.addView(views.apply(frame.context, frame))
        },
        modifier = Modifier.size(PreviewSize),
    )
}

private val PreviewSize = 180.dp
