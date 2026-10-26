package de.jeanlucmakiola.clockula.tile

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.tile.QuickTimerTileModel
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.timer.QuickTileTimer
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlin.time.toJavaInstant

/**
 * The quick-timer Quick Settings tile (#26): the quick-timer widget's twin.
 * At rest it shows the duration it starts; a tap starts a transient timer of
 * that length. While that timer is active the tile is on and shows when it
 * ends (or that it is paused, or done), and a tap resets it — all decided by
 * [QuickTileTimer], which this only renders and forwards to.
 *
 * Works on a locked device, deliberately: starting or stopping a kitchen
 * timer is something the timer notification already lets anyone do from the
 * lock screen, and asking for an unlock first would make the tile slower
 * than the notification it sits above. Long-pressing it opens
 * `ui/tile/TilePreferencesActivity.kt`, where its duration is chosen.
 *
 * Starting the timer brings up its foreground service through the engine, as
 * every other start does. Should the platform refuse that start, the timer
 * still runs and still rings — the AlarmManager slot is the timekeeper, the
 * service only its readout (`timer/android/ServiceTimerHandle.kt`).
 */
@AndroidEntryPoint
class QuickTimerTileService : TileService() {

    @Inject lateinit var quickTile: QuickTileTimer

    @Inject lateinit var zones: ZoneProvider

    /** The tap outlives the binding: the panel may unbind the moment it collapses. */
    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var listening: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        requestTileUpdate(this, QuickTimerTileService::class.java)
    }

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch { quickTile.model.collect(::show) }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        appScope.launch { quickTile.onTap() }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(model: QuickTimerTileModel) {
        val tile = qsTile ?: return
        val label = getString(R.string.tile_quick_timer_label)
        when (model) {
            is QuickTimerTileModel.AtRest -> {
                val duration = ClockFormat.countdown(model.duration)
                render(
                    tile,
                    Tile.STATE_INACTIVE,
                    label,
                    duration,
                    R.drawable.tile_ic_timer,
                )
            }
            is QuickTimerTileModel.Running -> {
                val endsAt = ZonedDateTime.ofInstant(model.endsAt.toJavaInstant(), zones.current()).toLocalTime()
                val subtitle = getString(R.string.tile_quick_timer_until, tileTime(endsAt))
                render(tile, Tile.STATE_ACTIVE, label, subtitle, R.drawable.tile_ic_timer)
            }
            is QuickTimerTileModel.Paused -> {
                val subtitle = getString(R.string.timer_paused_at, ClockFormat.countdown(model.remaining))
                render(tile, Tile.STATE_ACTIVE, label, subtitle, R.drawable.tile_ic_timer)
            }
            is QuickTimerTileModel.Expired -> {
                val subtitle = getString(R.string.widget_timer_expired)
                render(tile, Tile.STATE_ACTIVE, label, subtitle, R.drawable.tile_ic_timer)
            }
        }
    }
}
