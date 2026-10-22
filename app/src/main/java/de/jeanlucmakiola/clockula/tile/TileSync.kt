package de.jeanlucmakiola.clockula.tile

import android.content.Context
import android.service.quicksettings.TileService
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.timer.QuickTileTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/**
 * Keeps the two Quick Settings tiles in step with the app's state (#26) —
 * `WidgetSync`'s counterpart, collecting the same read-only flows the tiles
 * render. Both are *active* tiles, so nothing else ever redraws them outside
 * a click: on every change this asks the system to bind the tile, which then
 * collects and draws for itself. The process is alive whenever an engine
 * writes, so this sees every change; and every process start emits once,
 * which is the redraw after a reboot or a process death.
 *
 * Started once, from [de.jeanlucmakiola.clockula.ClockulaApp.onCreate], in
 * the app's `@ApplicationScope`.
 */
@Singleton
class TileSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmEngine: AlarmEngine,
    private val quickTile: QuickTileTimer,
) {

    suspend fun run(): Unit = coroutineScope {
        sync(alarmEngine.upcoming(), NextAlarmTileService::class.java)
        sync(quickTile.model, QuickTimerTileService::class.java)
    }

    @OptIn(FlowPreview::class)
    private fun CoroutineScope.sync(source: Flow<*>, tile: Class<out TileService>) = launch {
        source
            .distinctUntilChanged()
            // A burst of writes (an import's replace-all) is one redraw.
            .debounce(DEBOUNCE)
            .collect { requestTileUpdate(context, tile) }
    }

    private companion object {
        val DEBOUNCE = 150.milliseconds
    }
}
