package de.jeanlucmakiola.clockula.domain.widget

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** One quick-timer widget instance's own pick: the duration it starts on tap. */
data class QuickTimerWidgetSettings(val duration: Duration = DEFAULT) {
    companion object {
        val DEFAULT: Duration = 5.minutes
    }
}

/** Anything unreadable, or out of [TimerPresets]' own sane range, falls back to [QuickTimerWidgetSettings.DEFAULT]. */
fun parseQuickTimerDuration(raw: Long?): Duration {
    val duration = raw?.milliseconds
    return duration?.takeIf { it in TimerPresets.MIN..TimerPresets.MAX } ?: QuickTimerWidgetSettings.DEFAULT
}

/**
 * What the quick-timer widget shows: its configured [duration], and the
 * timer it started, while that one is still [active] (running, paused or
 * expired). `null` means the widget is at rest, offering to start.
 */
data class QuickTimerWidgetModel(val duration: Duration, val active: TimerWidgetItem?)

object QuickTimerWidgetPresenter {

    /**
     * [timerId] is the timer this widget instance last started. It is
     * transient (deleted on reset/stop), so once it is gone — or back to
     * idle — the widget is simply at rest again.
     */
    fun present(duration: Duration, timerId: Long?, timers: List<Timer>, elapsedRealtime: Duration, wallClock: Instant): QuickTimerWidgetModel {
        val own = timers.filter { it.id == timerId }
        val active = TimerWidgetPresenter.present(own, elapsedRealtime, wallClock).items.firstOrNull()
        return QuickTimerWidgetModel(duration, active)
    }
}
