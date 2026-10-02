package de.jeanlucmakiola.clockula.timer.receiver

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.receiver.HiltBroadcastReceiver
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.timer.QuickTimerIntents
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.widget.QuickTimerWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_QUICK_TIMER_ID_KEY
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

/**
 * The quick-timer widget's one tap: creates a fresh timer at the widget's
 * configured duration and starts it immediately — the same two-step path
 * `ui/timers/TimersViewModel.kt`'s quick-start button already uses. A
 * broadcast, not an activity, so tapping the widget never has to open the app
 * (the same reasoning as `TimerActionReceiver`/`StopwatchActionReceiver`, D16).
 */
@AndroidEntryPoint
class QuickTimerReceiver : HiltBroadcastReceiver() {

    @Inject lateinit var timers: TimerRepository

    @Inject lateinit var engine: TimerEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        if (intent.action != QuickTimerIntents.ACTION_START) return
        val durationMillis = intent.getLongExtra(QuickTimerIntents.EXTRA_DURATION_MILLIS, 0L)
        if (durationMillis <= 0L) return
        val appWidgetId = intent.getIntExtra(QuickTimerIntents.EXTRA_APP_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val pendingResult = goAsync()
        scope.launch {
            try {
                // Transient: the widget's own reset/stop deletes it rather
                // than leaving a stray idle timer in the Timers list.
                val id = timers.create(TimerDraft(duration = durationMillis.milliseconds, deleteAfterUse = true))
                engine.start(id)
                // Remember which timer this widget started, so it shows that
                // one's countdown and controls (`ui/widget/QuickTimerWidgetContent.kt`).
                val glanceId = runCatching { GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId) }.getOrNull()
                if (glanceId != null) {
                    updateAppWidgetState(context, glanceId) { prefs -> prefs[WIDGET_QUICK_TIMER_ID_KEY] = id }
                    QuickTimerWidget().update(context, glanceId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
