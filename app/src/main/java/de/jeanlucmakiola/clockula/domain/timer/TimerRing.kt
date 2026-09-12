package de.jeanlucmakiola.clockula.domain.timer

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * The timer ring's constants. Values rather than settings: v1 does not offer
 * them to the user (docs/PLAN.md §5, slice plan D11).
 */
object TimerRing {
    /**
     * How long an unacknowledged timer sounds before the noise stops (D11).
     * The same value as the alarm's and its own constant, free to diverge:
     * coupling the two would make one number answer two questions.
     */
    val AUTO_SILENCE_AFTER: Duration = 10.minutes

    /** What "+1 min" grants (D12). */
    val ADD_TIME: Duration = 1.minutes

    /** A timer's ring does not ramp: it is set by someone awake (D11). */
    const val RAMP_SECONDS: Int = 0

    /** The floor under every `delay` the service takes, so a rounding error cannot spin it. */
    val WAKE_FLOOR: Duration = 100.milliseconds
}
