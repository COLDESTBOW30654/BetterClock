package de.jeanlucmakiola.clockula.ui.widget.config

import android.widget.FrameLayout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetTapTarget
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.parseAnalogClockStyle
import de.jeanlucmakiola.clockula.domain.widget.parseClockWidgetTapTarget
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.widget.analogClockViews
import de.jeanlucmakiola.clockula.widget.AnalogClockWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_ANALOG_STYLE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_TAP_TARGET_KEY
import de.jeanlucmakiola.clockula.widget.setWidgetColors
import de.jeanlucmakiola.clockula.widget.widgetColors
import de.jeanlucmakiola.floret.components.Position

/**
 * The analog widget's configuration: its style, the tab a tap opens (#8) and,
 * on API 31+, its colours ([WidgetColorsSection]). Laid out like the digital
 * widget's — the live face above the settings, the style behind a row that
 * opens [WidgetStylePicker], saved with OK — since more than one setting
 * means a tap on a style can no longer be the whole answer.
 */
@AndroidEntryPoint
class AnalogClockConfigActivity : WidgetConfigActivity() {

    @Composable
    override fun Content() {
        // `null` until this instance's stored settings are read, as in the
        // digital config: neither an early save nor a late load can write
        // defaults over what the user has.
        var style by remember { mutableStateOf<AnalogClockStyle?>(null) }
        var tapTarget by remember { mutableStateOf(ClockWidgetTapTarget.ALARMS) }
        var colors by remember { mutableStateOf<WidgetColors?>(null) }
        LaunchedEffect(glanceId) {
            val state = getAppWidgetState(this@AnalogClockConfigActivity, PreferencesGlanceStateDefinition, glanceId)
            tapTarget = parseClockWidgetTapTarget(state[WIDGET_TAP_TARGET_KEY])
            style = parseAnalogClockStyle(state[WIDGET_ANALOG_STYLE_KEY])
            colors = state.widgetColors()
        }
        val current = style ?: return
        val currentColors = colors ?: return
        AnalogClockConfigScreen(
            style = current,
            onStyleChange = { style = it },
            tapTarget = tapTarget,
            onTapTargetChange = { tapTarget = it },
            colors = currentColors,
            onColorsChange = { colors = it },
            onSave = {
                save {
                    updateAppWidgetState(this@AnalogClockConfigActivity, glanceId) { prefs ->
                        prefs[WIDGET_ANALOG_STYLE_KEY] = current.name
                        prefs[WIDGET_TAP_TARGET_KEY] = tapTarget.name
                        prefs.setWidgetColors(currentColors)
                    }
                    AnalogClockWidget().update(this@AnalogClockConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        )
    }
}

@Composable
private fun AnalogClockConfigScreen(
    style: AnalogClockStyle,
    onStyleChange: (AnalogClockStyle) -> Unit,
    tapTarget: ClockWidgetTapTarget,
    onTapTargetChange: (ClockWidgetTapTarget) -> Unit,
    colors: WidgetColors,
    onColorsChange: (WidgetColors) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showStylePicker by remember { mutableStateOf(false) }

    WidgetSettingsScreen(
        title = stringResource(R.string.widget_analog_config_title),
        onSave = onSave,
        onDismiss = onDismiss,
        preview = { AnalogStylePreview(style, colors) },
    ) {
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.widget_config_style),
                summary = stringResource(analogStyleLabel(style)),
                position = Position.Alone,
                showArrow = true,
                onClick = { showStylePicker = true },
            )
        }
        Spacer(Modifier.height(12.dp))
        AdaptiveGroupCard {
            TapTargetRow(target = tapTarget, position = Position.Alone, onTargetChange = onTapTargetChange)
        }
        WidgetColorsSection(colors = colors, onColorsChange = onColorsChange, available = WidgetDynamicColorAvailable)
    }

    if (showStylePicker) {
        WidgetStylePicker(
            title = stringResource(R.string.widget_config_style),
            options = AnalogClockStyle.entries,
            selected = style,
            label = { stringResource(analogStyleLabel(it)) },
            preview = { AnalogStylePreview(it, colors) },
            onSelect = onStyleChange,
            onDismiss = { showStylePicker = false },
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
private fun AnalogStylePreview(style: AnalogClockStyle, colors: WidgetColors) {
    val context = LocalContext.current
    val views = remember(style, colors) { analogClockViews(context, style, PreviewSize.value, colors) }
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
