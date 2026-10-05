package de.jeanlucmakiola.clockula.domain.widget

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The quick-timer widget's one setting: the duration it starts on tap. */
object QuickTimerWidgetSettings {
    val DEFAULT: Duration = 5.minutes

    /**
     * 59:59 — the Scallop's readout is sized for "MM:SS", so the widget never
     * offers (or reads back) anything that would format as "H:MM:SS".
     */
    val MAX: Duration = 59.minutes + 59.seconds

    /**
     * What the config screen lists: the Timers screen's own built-in quick
     * starts, up to [MAX]. Anything else in range is typed in as a custom
     * duration.
     */
    val OPTIONS: List<Duration> = TimerPresets.BUILT_IN.filter { it <= MAX }

    /** Whether the widget can start [duration]: [TimerPresets.MIN]..[MAX], whether listed or typed. */
    fun accepts(duration: Duration): Boolean = duration in TimerPresets.MIN..MAX

    /** A stored [duration] that isn't one of [OPTIONS] — the config screen's "Custom" row. */
    fun isCustom(duration: Duration): Boolean = duration !in OPTIONS
}

/** Anything unreadable, or one [QuickTimerWidgetSettings.accepts] refuses, falls back to [QuickTimerWidgetSettings.DEFAULT]. */
fun parseQuickTimerDuration(raw: Long?): Duration {
    val duration = raw?.milliseconds
    return duration?.takeIf(QuickTimerWidgetSettings::accepts) ?: QuickTimerWidgetSettings.DEFAULT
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
