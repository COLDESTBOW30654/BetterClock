package de.jeanlucmakiola.clockula.domain.widget

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.timer.TimerReadings
import kotlin.time.Duration
import kotlin.time.Instant

data class TimerWidgetItem(
    val id: Long,
    val label: String,
    val mode: TimerMode,
    val remaining: Duration,
    val duration: Duration,
    val endsAtWallClock: Instant?,
)

/** Empty means idle: no active timer to show, the widget's "New timer" state. */
data class TimerWidgetModel(val items: List<TimerWidgetItem>)

object TimerWidgetPresenter {

    /** The widget shows at most this many rows, even on a large size. */
    const val MAX_ITEMS = 3

    /**
     * Up to [MAX_ITEMS] active timers, in the app's one subject order
     * (`TimerReadings.active` — expired, then running by least remaining, then
     * paused): the same precedence the live pill and the notification already
     * use, so the widget never disagrees with them about which timer matters.
     */
    fun present(timers: List<Timer>, elapsedRealtime: Duration, wallClock: Instant): TimerWidgetModel {
        val active = TimerReadings.active(timers, elapsedRealtime, wallClock)
        val items = active.take(MAX_ITEMS).map { reading ->
            TimerWidgetItem(
                id = reading.timer.id,
                label = reading.timer.label,
                mode = reading.mode,
                remaining = reading.remaining,
                duration = reading.timer.duration,
                endsAtWallClock = reading.timer.endsAtWallClock,
            )
        }
        return TimerWidgetModel(items)
    }
}
