package de.jeanlucmakiola.clockula.domain.timer

import kotlin.time.Duration
import kotlin.time.Instant

enum class TimerNotificationAction { PAUSE, RESUME, RESET, ADD_MINUTE }

data class TimerNotificationState(
    val subjectId: Long,
    /** Verbatim; blank stays blank — the notification supplies the fallback. */
    val label: String,
    val mode: TimerMode,
    val remaining: Duration,
    val duration: Duration,
    /** The chronometer's wall-clock base. Non-null only for a RUNNING subject with a wall-clock end. */
    val chronometerBase: Instant?,
    val otherActiveTimers: Int,
    val actions: List<TimerNotificationAction>,
    /** False exactly once per ring session, so expiry heads-up once and a countdown never does. */
    val alertOnce: Boolean,
)

/** One notification for however many timers: the subject, and a count (D17). */
object TimerNotificationPolicy {
    /**
     * Null when nothing is active. [active] is [TimerReadings.active]'s output.
     * [ringSuppressed] is a ringing alarm holding the timer's ring back: its
     * heads-up waits too, rather than popping over the alarm's screen and
     * then, when the alarm ends, a second time.
     */
    fun stateFor(
        active: List<TimerReading>,
        alreadyAlerted: Boolean,
        ringSuppressed: Boolean = false,
    ): TimerNotificationState? {
        val subject = TimerReadings.subject(active) ?: return null
        return TimerNotificationState(
            subjectId = subject.timer.id,
            label = subject.timer.label,
            mode = subject.mode,
            remaining = subject.remaining,
            duration = subject.timer.duration,
            // The platform renders the countdown, so the service posts once per
            // state change rather than once per second (D19). A running row with
            // no wall-clock end is corrupt: fall back to a static readout rather
            // than count to a wrong instant.
            chronometerBase = subject.timer.endsAtWallClock
                ?.takeIf { subject.mode == TimerMode.RUNNING },
            // `active` has already dropped the idle rows, so the others are the
            // rest of this list — never a negative.
            otherActiveTimers = (active.size - 1).coerceAtLeast(0),
            actions = actionsFor(subject.mode),
            // An expiry heads-ups exactly once; a countdown update never does,
            // and there is no second notification and no channel gymnastics.
            alertOnce = subject.mode != TimerMode.EXPIRED || alreadyAlerted || ringSuppressed,
        )
    }

    /**
     * The card's own controls in the card's order (#36): Stop, then Pause or
     * Resume, then +1 min. A running timer leaves Stop out: the shade's
     * buttons all look alike and sit side by side, it has no Undo for a Stop
     * that lands on the wrong one, and a measurement lost that way can't be
     * had back; Pause first, and Stop is there. A ringing timer has nothing
     * to pause, so it keeps Stop and +1 min.
     */
    private fun actionsFor(mode: TimerMode): List<TimerNotificationAction> = when (mode) {
        TimerMode.RUNNING -> listOf(TimerNotificationAction.PAUSE, TimerNotificationAction.ADD_MINUTE)
        TimerMode.PAUSED -> listOf(
            TimerNotificationAction.RESET,
            TimerNotificationAction.RESUME,
            TimerNotificationAction.ADD_MINUTE,
        )
        TimerMode.EXPIRED -> listOf(TimerNotificationAction.RESET, TimerNotificationAction.ADD_MINUTE)
        TimerMode.IDLE -> emptyList()
    }
}
