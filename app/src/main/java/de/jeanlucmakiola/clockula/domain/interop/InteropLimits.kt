package de.jeanlucmakiola.clockula.domain.interop

import de.jeanlucmakiola.clockula.domain.ClockLimits

/** The bounds an extra from another process is read against (M9 D5, D19). */
object InteropLimits {
    const val MAX_LABEL_LENGTH: Int = 256
    const val MAX_URI_LENGTH: Int = 2_048

    val HOURS: IntRange = 0..23
    val MINUTES: IntRange = 0..59

    /** The contract's own range for `EXTRA_LENGTH`, in seconds. */
    val TIMER_SECONDS: IntRange = 1..86_400

    /** `ClockPrefs`' own clamp: an intent cannot ask for a snooze the user could not choose. */
    val SNOOZE_MINUTES: IntRange = ClockLimits.SNOOZE_MINUTES

    val RINGTONE_SCHEMES: List<String> = listOf("content://", "android.resource://")
}
