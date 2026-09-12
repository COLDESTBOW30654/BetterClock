package de.jeanlucmakiola.clockula.domain.timer

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.Timer

/** A timer's one override collapsed against the app-wide defaults (D27). */
data class TimerSettings(
    val ringtoneUri: String?,
    val vibrate: Boolean,
    val rampSeconds: Int,
)

/**
 * The ringtone is the timer's own when it has one, the app default otherwise;
 * vibration is app-wide, and the ramp is always zero — a timer's ring does not
 * ramp, so the ramp is not a setting to inherit (D11, D27).
 */
fun Timer.resolveSettings(defaults: ClockDefaults): TimerSettings = TimerSettings(
    ringtoneUri = ringtoneUri ?: defaults.timerRingtoneUri,
    vibrate = defaults.vibrate,
    rampSeconds = TimerRing.RAMP_SECONDS,
)
