package de.jeanlucmakiola.clockula.domain

/**
 * The app-wide defaults an alarm or timer inherits when it has no override.
 * Backed by DataStore, edited in M10's settings screen.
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
    /**
     * The world clock tab's readouts to the second, with a second hand on the
     * face. Off by default: it is the one setting that makes the tab wake every
     * second rather than every minute.
     */
    val worldClockSeconds: Boolean = false,
)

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
