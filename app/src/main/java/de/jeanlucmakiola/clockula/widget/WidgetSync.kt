package de.jeanlucmakiola.clockula.widget

import android.content.Context
import android.service.quicksettings.TileService
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.tile.NextAlarmTileService
import de.jeanlucmakiola.clockula.tile.QuickTimerTileService
import de.jeanlucmakiola.clockula.tile.requestTileUpdate
import de.jeanlucmakiola.clockula.timer.QuickTileTimer
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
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
 * Each flow re-renders only the widgets that read it: a stopwatch lap redraws
 * the stopwatch, not the clocks. The quick-timer widget follows the timers,
 * since it shows the countdown of the timer it started
 * (`widget/QuickTimerWidget.kt`). The analog clock reads none of them; its
 * date is kept current by [MidnightRefresh].
 *
 * The two Quick Settings tiles (#26) are kept here too: both are *active*
 * tiles, so nothing redraws them outside a click unless the app asks the
 * system to bind them, which is what a change here does. The next-alarm tile
 * rides the next-alarm widget's flow; the quick-timer tile follows its own
 * model, which covers its timer, its remembered id and its duration.
 *
 * Started once, from [de.jeanlucmakiola.clockula.ClockulaApp.onCreate], in the
 * app's `@ApplicationScope` — never driven by a `Ticker`, so an idle home
 * screen costs nothing between writes. Every process start emits once, which
 * is also the tiles' redraw after a reboot or a process death.
 */
@Singleton
class WidgetSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmEngine: AlarmEngine,
    private val timers: TimerRepository,
    private val stopwatch: StopwatchRepository,
    private val worldClocks: WorldClockRepository,
    private val quickTile: QuickTileTimer,
) {

    suspend fun run(): Unit = coroutineScope {
        sync(alarmEngine.upcoming(), NextAlarmWidget(), tiles = listOf(NextAlarmTileService::class.java))
        sync(timers.timers(), TimerWidget(), QuickTimerWidget())
        // The tile's own model rather than the timers alone: its duration
        // (a pick, or a restored backup) and its timer id are part of it too.
        sync(quickTile.model, tiles = listOf(QuickTimerTileService::class.java))
        // A lap leaves the run untouched, so the lap count is watched too.
        sync(combine(stopwatch.run(), stopwatch.laps()) { run, laps -> run to laps.size }, StopwatchWidget())
        sync(worldClocks.worldClocks(), ClockWidget())
    }

    @OptIn(FlowPreview::class)
    private fun CoroutineScope.sync(
        source: Flow<*>,
        vararg widgets: GlanceAppWidget,
        tiles: List<Class<out TileService>> = emptyList(),
    ) = launch {
        source
            .distinctUntilChanged()
            // A burst of writes (an import's replace-all, a reorder) collapses
            // to one redraw rather than one per row.
            .debounce(DEBOUNCE)
            .collect {
                tiles.forEach { requestTileUpdate(context, it) }
                widgets.forEach { it.updateAll(context) }
            }
    }

    private companion object {
        val DEBOUNCE = 150.milliseconds
    }
}
