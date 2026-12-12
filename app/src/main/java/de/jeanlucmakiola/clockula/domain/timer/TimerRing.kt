package de.jeanlucmakiola.clockula.domain.timer

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * The timer ring's constants. Values rather than settings (docs/PLAN.md §5,
 * slice plan D11). How long an unacknowledged timer sounds before the noise
 * stops became a setting in #17, `ClockDefaults.timerSilenceAfter`: its own
 * rather than the alarm's, because coupling the two would make one number
 * answer two questions. The ramp was one of them until it became
 * `ClockDefaults.timerVolumeRampSeconds` (#22).
 */
object TimerRing {
    /** What "+1 min" grants (D12). */
    val ADD_TIME: Duration = 1.minutes

    /** The floor under every `delay` the service takes, so a rounding error cannot spin it. */
    val WAKE_FLOOR: Duration = 100.milliseconds

    /**
     * How far into its ramp a ring is, from what is left of its [window]
     * (the "Silence after" setting's, opened when the session first sounded). A ring
     * restarted mid-session — handed to another expired timer, back after an
     * alarm held it, or a recreated service — carries on from there rather than
     * ramping again from a whisper. Zero for a session that has not sounded.
     */
    fun rampElapsed(silenceIn: Duration?, window: Duration): Duration =
        silenceIn?.let { (window - it).coerceAtLeast(Duration.ZERO) } ?: Duration.ZERO
}
