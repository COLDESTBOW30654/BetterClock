package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import de.jeanlucmakiola.clockula.widget.QuickTimerWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_QUICK_TIMER_DURATION_KEY
import de.jeanlucmakiola.floret.components.OptionPicker

/**
 * The quick-timer widget's entire configuration: which duration it starts on
 * tap — [QuickTimerWidgetSettings.OPTIONS], the Timers screen's own built-in
 * quick-start durations up to the widget's 59:59 cap. Like
 * [AnalogClockConfigActivity], tapping an option saves and finishes
 * immediately.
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
        OptionPicker(
            title = stringResource(R.string.widget_quick_timer_config_title),
            options = QuickTimerWidgetSettings.OPTIONS,
            selected = duration,
            label = { ClockFormat.countdown(it) },
            onSelect = { picked ->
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
