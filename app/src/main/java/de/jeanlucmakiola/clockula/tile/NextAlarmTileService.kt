package de.jeanlucmakiola.clockula.tile

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetModel
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetPresenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.TextStyle
import javax.inject.Inject

/**
 * The next-alarm Quick Settings tile (#26): "Next alarm" over the day and
 * time of the next one, or "No alarms"; a tap opens the Alarms tab.
 *
 * It reads the next-alarm widget's own model ([NextAlarmWidgetPresenter]),
 * so the tile, the widget and the Alarms tab cannot disagree about which
 * alarm is next. The day is always the weekday's name, never "Today": an
 * active tile is redrawn only when an alarm changes (`widget/WidgetSync.kt`)
 * or the clock or zone does (`SystemEventReceiver`), and
 * "Today" would go stale at midnight with nothing to redraw it.
 */
@AndroidEntryPoint
class NextAlarmTileService : TileService() {

    @Inject lateinit var alarmEngine: AlarmEngine

    @Inject lateinit var wallClock: WallClock

    @Inject lateinit var zones: ZoneProvider

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var listening: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        requestTileUpdate(this, NextAlarmTileService::class.java)
    }

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch {
            alarmEngine.upcoming()
                .map { NextAlarmWidgetPresenter.present(it, wallClock.now(), zones.current()) }
                .collect(::show)
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        openApp(AlarmIntents.ACTION_SHOW_ALARMS)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(model: NextAlarmWidgetModel) {
        val tile = qsTile ?: return
        val label = getString(R.string.tile_next_alarm_label)
        val day = model.dayOfWeek
        if (!model.hasAlarm || day == null) {
            render(tile, Tile.STATE_INACTIVE, label, getString(R.string.tile_next_alarm_empty), R.drawable.widget_ic_alarm_off)
            return
        }
        val locale = resources.configuration.locales[0]
        val subtitle = getString(
            R.string.tile_next_alarm_subtitle,
            day.getDisplayName(TextStyle.SHORT, locale),
            tileTime(LocalTime.of(model.hour, model.minute)),
        )
        render(tile, Tile.STATE_ACTIVE, label, subtitle, R.drawable.widget_ic_alarm)
    }
}
