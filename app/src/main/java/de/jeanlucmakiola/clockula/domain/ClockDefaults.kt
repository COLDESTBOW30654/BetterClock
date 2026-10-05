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
)
