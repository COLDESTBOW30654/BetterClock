package de.jeanlucmakiola.clockula.ui.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetSettings
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration
import de.jeanlucmakiola.clockula.ui.theme.ClockulaTheme
import de.jeanlucmakiola.clockula.widget.QuickTimerWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_QUICK_TIMER_DURATION_KEY
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The quick-timer widget's entire configuration: which built-in duration it
 * starts on tap — reuses `domain/timer/TimerPresets.BUILT_IN`, the same list
 * the Timers screen's own quick-start row offers, so this picker never
 * invents a second set of durations. Like [AnalogClockConfigActivity], tapping
 * an option saves and finishes immediately.
 */
@AndroidEntryPoint
class QuickTimerConfigActivity : ComponentActivity() {

    @Inject lateinit var settingsPrefs: SettingsPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, resultIntent(appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // A stale id (the widget removed meanwhile) or one that isn't ours
        // throws here; there is nothing to configure, so just close.
        val glanceId = runCatching { GlanceAppWidgetManager(this).getGlanceIdBy(appWidgetId) }.getOrNull()
        if (glanceId == null) {
            finish()
            return
        }
        enableEdgeToEdge()

        setContent {
            val appearance by settingsPrefs.appearance.collectAsState(initial = Appearance())
            var duration by remember { mutableStateOf(QuickTimerWidgetSettings.DEFAULT) }
            LaunchedEffect(glanceId) {
                val state = getAppWidgetState(this@QuickTimerConfigActivity, PreferencesGlanceStateDefinition, glanceId)
                duration = parseQuickTimerDuration(state[WIDGET_QUICK_TIMER_DURATION_KEY])
            }
            val darkTheme = appearance.themeMode.isDark(isSystemInDarkTheme())
            ClockulaTheme(darkTheme = darkTheme, dynamicColor = appearance.dynamicColor) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {}
                OptionPicker(
                    title = stringResource(R.string.widget_quick_timer_config_title),
                    options = TimerPresets.BUILT_IN,
                    selected = duration,
                    label = { ClockFormat.countdown(it) },
                    onSelect = { picked ->
                        lifecycleScope.launch {
                            updateAppWidgetState(this@QuickTimerConfigActivity, glanceId) { prefs ->
                                prefs[WIDGET_QUICK_TIMER_DURATION_KEY] = picked.inWholeMilliseconds
                            }
                            QuickTimerWidget().update(this@QuickTimerConfigActivity, glanceId)
                            setResult(RESULT_OK, resultIntent(appWidgetId))
                            finish()
                        }
                    },
                    onDismiss = { finish() },
                )
            }
        }
    }

    private fun resultIntent(appWidgetId: Int) =
        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
}
