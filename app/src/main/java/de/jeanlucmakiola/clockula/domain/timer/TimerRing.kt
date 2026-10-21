package de.jeanlucmakiola.clockula.domain.timer

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * The timer ring's constants. Values rather than settings (docs/PLAN.md §5,
 * slice plan D11). How long an unacknowledged timer sounds before the noise
 * stops became a setting in #17, `ClockDefaults.timerSilenceAfter`: its own
 * rather than the alarm's, because coupling the two would make one number
 * answer two questions.
 */
object TimerRing {
    /** What "+1 min" grants (D12). */
    val ADD_TIME: Duration = 1.minutes

    /** A timer's ring does not ramp: it is set by someone awake (D11). */
    const val RAMP_SECONDS: Int = 0

    /** The floor under every `delay` the service takes, so a rounding error cannot spin it. */
    val WAKE_FLOOR: Duration = 100.milliseconds
}
