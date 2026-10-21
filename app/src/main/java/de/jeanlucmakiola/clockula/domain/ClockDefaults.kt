package de.jeanlucmakiola.clockula.domain

import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import kotlin.time.Duration

/**
 * The app-wide defaults an alarm or timer inherits when it has no override.
 * Backed by DataStore, edited in M10's settings screen.
 *
 * The two silence-after values are app-wide only: no alarm or timer overrides
 * them (#17). They are stored as [SilenceAfter] minutes; read them as a window
 * through [alarmSilenceAfter] and [timerSilenceAfter].
 */
data class ClockDefaults(
    val snoozeMinutes: Int = 10,
    val snoozeLimit: Int = 3,
    val vibrate: Boolean = true,
    val volumeRampSeconds: Int = 15,
    val alarmRingtoneUri: String? = null,
    val timerRingtoneUri: String? = null,
    val dismissChallenge: DismissChallenge = DismissChallenge.NONE,
    val homeZoneId: String? = null,
    val alarmSilenceAfterMinutes: Int = SilenceAfter.DEFAULT_MINUTES,
    val timerSilenceAfterMinutes: Int = SilenceAfter.DEFAULT_MINUTES,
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
    val SILENCE_AFTER_MINUTES: IntRange = SilenceAfter.MINUTES
}
