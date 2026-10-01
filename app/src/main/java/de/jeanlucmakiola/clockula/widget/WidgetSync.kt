package de.jeanlucmakiola.clockula.widget

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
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
 * Keeps the three widgets in step with the app's own state, event-driven —
 * `updatePeriodMillis = 0` on every widget — by collecting the same read-only
 * flows the shell already reads (`AlarmEngine.upcoming()`, `TimerRepository.
 * timers()`, `WorldClockRepository.worldClocks()`). This covers every engine
 * write and every `SystemEventReceiver` path, because the process is alive
 * whenever those run — it touches no engine itself, only re-renders.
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
    private val worldClocks: WorldClockRepository,
) {

    @OptIn(FlowPreview::class)
    suspend fun run() {
        combine(
            alarmEngine.upcoming(),
            timers.timers(),
            worldClocks.worldClocks(),
        ) { upcoming, timerRows, clocks -> Triple(upcoming, timerRows, clocks) }
            .distinctUntilChanged()
            // A burst of writes (an import's replace-all, a reorder) collapses
            // to one redraw rather than one per row.
            .debounce(DEBOUNCE)
            .collect { updateAll() }
    }

    private suspend fun updateAll() {
        NextAlarmWidget().updateAll(context)
        TimerWidget().updateAll(context)
        ClockWidget().updateAll(context)
    }

    private companion object {
        val DEBOUNCE = 150.milliseconds
    }
}
