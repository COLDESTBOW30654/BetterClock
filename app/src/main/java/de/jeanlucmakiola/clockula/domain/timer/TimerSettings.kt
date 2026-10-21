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
 * vibration and the ramp are the timers' own app-wide settings, never the
 * alarms' (D27, #22). Neither has a per-timer override.
 */
fun Timer.resolveSettings(defaults: ClockDefaults): TimerSettings = TimerSettings(
    ringtoneUri = ringtoneUri ?: defaults.timerRingtoneUri,
    vibrate = defaults.timerVibrate,
    rampSeconds = defaults.timerVolumeRampSeconds,
)

