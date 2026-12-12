package de.jeanlucmakiola.clockula.domain

import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import kotlin.time.Duration

/**
 * The app-wide defaults an alarm or timer inherits when it has no override.
 * Backed by DataStore, edited in M10's settings screen.
 *
 * The two silence-after values are app-wide only: no alarm or timer overrides
 * them (#17). They are stored as [SilenceAfter] minutes; read them as a window
 * through [alarmSilenceAfter] and [timerSilenceAfter]. [volumeButtons] has no
 * per-alarm override either (#18); it lives here because it is edited and
 * backed up with the rest of the alarm settings.
 *
 * [vibrate] and [volumeRampSeconds] are the alarms'; timers have their own
 * [timerVibrate] and [timerVolumeRampSeconds], because a kitchen timer that
 * should just beep is not an alarm that should wake someone. They start as
 * timers have always rung: vibrating like the alarms' default, unramped.
 */
data class ClockDefaults(
    val snoozeMinutes: Int = 10,
    val snoozeLimit: Int = 3,
    val vibrate: Boolean = true,
    val volumeRampSeconds: Int = 15,
    val alarmRingtoneUri: String? = null,
    val timerRingtoneUri: String? = null,
    val timerVibrate: Boolean = true,
    val timerVolumeRampSeconds: Int = 0,
    val dismissChallenge: DismissChallenge = DismissChallenge.NONE,
    val homeZoneId: String? = null,
    val alarmSilenceAfterMinutes: Int = SilenceAfter.DEFAULT_MINUTES,
    val timerSilenceAfterMinutes: Int = SilenceAfter.DEFAULT_MINUTES,
    val volumeButtons: VolumeButtonAction = VolumeButtonAction.CONTROL_VOLUME,
    /** The World clock tab's temporary local-time row while travelling (#24). */
    val automaticLocalClock: Boolean = true,
) {
    /** How long a ringing alarm rings before it is silenced as missed. */
    val alarmSilenceAfter: Duration get() = SilenceAfter.window(alarmSilenceAfterMinutes)

    /** How long a finished timer sounds before the noise stops. */
    val timerSilenceAfter: Duration get() = SilenceAfter.window(timerSilenceAfterMinutes)
}

/**
 * The ranges a user can choose from, for the defaults and for an alarm's own
 * overrides alike. Anything read back from disk or a backup is clamped into
 * them, so a value no picker offers never reaches the engine.
 */
object ClockLimits {
    val SNOOZE_MINUTES: IntRange = 1..60
    val SNOOZE_LIMIT: IntRange = 0..10
    val VOLUME_RAMP_SECONDS: IntRange = 0..60
}
