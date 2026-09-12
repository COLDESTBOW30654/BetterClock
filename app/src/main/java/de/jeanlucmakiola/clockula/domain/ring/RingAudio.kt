package de.jeanlucmakiola.clockula.domain.ring

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * The audio chain's constants, shared by both ring paths. They moved out of
 * `AlarmRing` when the timer's ring started using the same player: a constant
 * named for one caller reads as that caller's private business (slice plan D8).
 */
object RingAudio {
    /** How often a ringing service steps the volume ramp. */
    val RAMP_TICK: Duration = 200.milliseconds

    /** The ramp's floor — a ramping ring never starts at true silence. */
    const val MIN_VOLUME: Float = 0.05f
}
