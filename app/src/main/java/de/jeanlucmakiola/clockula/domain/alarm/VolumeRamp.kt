package de.jeanlucmakiola.clockula.domain.alarm

import kotlin.time.Duration

/**
 * Quadratic in amplitude is roughly linear in perceived loudness, so the ramp
 * sounds like a steady climb rather than a jump at the end.
 */
object VolumeRamp {
    /** `AlarmRing.MIN_VOLUME`..1f. Never throws. */
    fun levelAt(elapsed: Duration, ramp: Duration): Float {
        if (ramp <= Duration.ZERO || elapsed >= ramp) return 1f
        if (elapsed <= Duration.ZERO) return AlarmRing.MIN_VOLUME

        val progress = (elapsed / ramp).toFloat()
        val level = AlarmRing.MIN_VOLUME + (1f - AlarmRing.MIN_VOLUME) * progress * progress
        return level.coerceIn(AlarmRing.MIN_VOLUME, 1f)
    }
}
