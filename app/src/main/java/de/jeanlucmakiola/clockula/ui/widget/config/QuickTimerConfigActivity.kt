package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetSettings
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration
import de.jeanlucmakiola.clockula.ui.timers.TimerDurationDialog
import de.jeanlucmakiola.clockula.widget.QuickTimerWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_QUICK_TIMER_DURATION_KEY
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.SelectedCheck
import de.jeanlucmakiola.floret.components.positionOf
import kotlin.time.Duration

/**
 * The quick-timer widget's entire configuration: which duration it starts on
 * tap — one of [QuickTimerWidgetSettings.OPTIONS], the Timers screen's own
 * built-in quick-start durations up to the widget's 59:59 cap, or a custom
 * one typed on the timer keypad. Like [AnalogClockConfigActivity], picking a
 * duration saves and finishes immediately.
 */
@AndroidEntryPoint
class QuickTimerConfigActivity : WidgetConfigActivity() {

    @Composable
    override fun Content() {
        var duration by remember { mutableStateOf(QuickTimerWidgetSettings.DEFAULT) }
        LaunchedEffect(glanceId) {
            val state = getAppWidgetState(this@QuickTimerConfigActivity, PreferencesGlanceStateDefinition, glanceId)
            duration = parseQuickTimerDuration(state[WIDGET_QUICK_TIMER_DURATION_KEY])
        }
        QuickTimerPicker(
            selected = duration,
            onSelect = { picked ->
                duration = picked
                save {
                    updateAppWidgetState(this@QuickTimerConfigActivity, glanceId) { prefs ->
                        prefs[WIDGET_QUICK_TIMER_DURATION_KEY] = picked.inWholeMilliseconds
                    }
                    QuickTimerWidget().update(this@QuickTimerConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        )
    }
}

/**
 * The listed durations, then "Custom…", which opens the timer keypad. A
 * stored duration that isn't listed marks the Custom row instead, with the
 * value as its summary, so the picker always shows what the widget starts.
 */
@Composable
private fun QuickTimerPicker(selected: Duration, onSelect: (Duration) -> Unit, onDismiss: () -> Unit) {
    var typing by rememberSaveable { mutableStateOf(false) }
    val options = QuickTimerWidgetSettings.OPTIONS
    val count = options.size + 1

    FullScreenPicker(title = stringResource(R.string.widget_quick_timer_config_title), onDismiss = onDismiss) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            GroupedRow(
                title = ClockFormat.countdown(option),
                position = positionOf(index, count),
                selected = isSelected,
                trailing = if (isSelected) {
                    { SelectedCheck() }
                } else {
                    null
                },
                onClick = { onSelect(option) },
            )
        }
        val custom = QuickTimerWidgetSettings.isCustom(selected)
        GroupedRow(
            title = stringResource(R.string.widget_quick_timer_custom),
            summary = if (custom) ClockFormat.countdown(selected) else null,
            position = positionOf(options.size, count),
            selected = custom,
            trailing = if (custom) {
                { SelectedCheck() }
            } else {
                null
            },
            onClick = { typing = true },
        )
    }

    if (typing) {
        TimerDurationDialog(
            title = stringResource(R.string.widget_quick_timer_custom_title),
            accepts = QuickTimerWidgetSettings::accepts,
            rangeHint = stringResource(R.string.widget_quick_timer_range_hint),
            onConfirm = {
                typing = false
                onSelect(it)
            },
            onDismiss = { typing = false },
        )
    }
}
