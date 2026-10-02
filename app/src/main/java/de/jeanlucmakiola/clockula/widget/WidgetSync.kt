package de.jeanlucmakiola.clockula.widget

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/**
 * Keeps the widgets in step with the app's own state, event-driven —
 * `updatePeriodMillis = 0` on every widget — by collecting the same read-only
 * flows the shell already reads (`AlarmEngine.upcoming()`, `TimerRepository.
 * timers()`, `StopwatchRepository.run()`, `WorldClockRepository.worldClocks()`).
 * This covers every engine write and every `SystemEventReceiver` path,
 * because the process is alive whenever those run — it touches no engine
 * itself, only re-renders.
 *
 * The quick-timer widget follows the timers too: it shows the countdown of
 * the timer it started (`widget/QuickTimerWidget.kt`).
 *
 * Started once, from [de.jeanlucmakiola.clockula.ClockulaApp.onCreate], in the
 * app's `@ApplicationScope` — never driven by a `Ticker`, so an idle home
 * screen costs nothing between writes.
 */
@Singleton
class WidgetSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmEngine: AlarmEngine,
    private val timers: TimerRepository,
    private val stopwatch: StopwatchRepository,
    private val worldClocks: WorldClockRepository,
) {

    @OptIn(FlowPreview::class)
    suspend fun run() {
        combine(
            alarmEngine.upcoming(),
            timers.timers(),
            // A lap leaves the run untouched, so the lap count is watched too.
            combine(stopwatch.run(), stopwatch.laps()) { run, laps -> run to laps.size },
            worldClocks.worldClocks(),
        ) { upcoming, timerRows, stopwatchRun, clocks ->
            WidgetSyncState(upcoming, timerRows, stopwatchRun, clocks)
        }
            .distinctUntilChanged()
            // A burst of writes (an import's replace-all, a reorder) collapses
            // to one redraw rather than one per row.
            .debounce(DEBOUNCE)
            .collect { updateAll() }
    }

    private suspend fun updateAll() {
        NextAlarmWidget().updateAll(context)
        TimerWidget().updateAll(context)
        StopwatchWidget().updateAll(context)
        ClockWidget().updateAll(context)
        AnalogClockWidget().updateAll(context)
        QuickTimerWidget().updateAll(context)
    }

    private companion object {
        val DEBOUNCE = 150.milliseconds
    }
}

/** `combine` has no tuple wider than a `Triple`; this is the four-flow one. */
private data class WidgetSyncState<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
