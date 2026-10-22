package de.jeanlucmakiola.clockula.domain.tile

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetPresenter
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * What the quick-timer Quick Settings tile shows. The tile is the quick-timer
 * widget's twin (`domain/widget/QuickTimerWidgetSettings.kt`): one duration,
 * and the transient timer it last started while that one is still active.
 *
 * Nothing here ticks. A tile is redrawn only when the app asks it to be, so a
 * running timer shows when it **ends** — an absolute wall-clock time that
 * cannot go stale between the writes that refresh it — never a countdown.
 */
sealed interface QuickTimerTileModel {

    /** Offering to start a timer of [duration]; a tap starts one. */
    data class AtRest(val duration: Duration) : QuickTimerTileModel

    /**
     * Its timer [timerId] active. A tap resets it — which, for a transient
     * timer, stops it (or its ring) and deletes it, as the widget's second
     * tap does.
     */
    sealed interface Active : QuickTimerTileModel {
        val timerId: Long
    }

    /** Its timer counting down, due at [endsAt]. */
    data class Running(override val timerId: Long, val endsAt: Instant) : Active

    /** Its timer paused with [remaining] left. */
    data class Paused(override val timerId: Long, val remaining: Duration) : Active

    /** Its timer ringing. */
    data class Expired(override val timerId: Long) : Active
}

object QuickTimerTilePresenter {

    /**
     * [timerId] is the timer the tile last started; once it is deleted or back
     * to idle, the tile is at rest again. The same selection as the widget's,
     * so the two can never disagree about whether a quick timer is "theirs".
     */
    fun present(
        duration: Duration,
        timerId: Long?,
        timers: List<Timer>,
        elapsedRealtime: Duration,
        wallClock: Instant,
    ): QuickTimerTileModel {
        val active = QuickTimerWidgetPresenter.present(duration, timerId, timers, elapsedRealtime, wallClock).active
            ?: return QuickTimerTileModel.AtRest(duration)
        return when (active.mode) {
            // The stored end, which the engine re-anchors on a clock change,
            // rather than one re-derived per read: two clocks read a moment
            // apart would make every emission a "change".
            TimerMode.RUNNING -> QuickTimerTileModel.Running(active.id, active.endsAtWallClock ?: (wallClock + active.remaining))
            TimerMode.PAUSED -> QuickTimerTileModel.Paused(active.id, active.remaining)
            TimerMode.EXPIRED -> QuickTimerTileModel.Expired(active.id)
            // Never active, so never reached; at rest is the honest reading.
            TimerMode.IDLE -> QuickTimerTileModel.AtRest(duration)
        }
    }
}
