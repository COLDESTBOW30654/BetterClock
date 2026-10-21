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

/**
 * The ramp a ring actually starts with. A [handover] — the sounding timer
 * changes while the ring goes on, because a second one expired and sorts first
 * or the first was stopped with another still expired — starts at full volume:
 * the user has already heard the ring, and starting the ramp over would drop it
 * to a whisper partway through.
 */
fun TimerSettings.rampSecondsFor(handover: Boolean): Int = if (handover) 0 else rampSeconds
