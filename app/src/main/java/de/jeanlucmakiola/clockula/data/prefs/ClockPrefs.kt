package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.ClockLimits
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.Zones
import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.booleanPref
import de.jeanlucmakiola.floret.prefs.enumPref
import de.jeanlucmakiola.floret.prefs.intPref
import de.jeanlucmakiola.floret.prefs.nullableStringPref

/**
 * The clock defaults' on-disk keys. Reads and writes both clamp through
 * [Pref.map], so a value the user could never choose — a hand-edited file, a
 * restored backup from a future version — cannot come back out of the store.
 */
object ClockPrefs {

    val snoozeMinutes: Pref<Int> = intPref("default_snooze_minutes", 10).clampedTo(ClockLimits.SNOOZE_MINUTES)

    val snoozeLimit: Pref<Int> = intPref("default_snooze_limit", 3).clampedTo(ClockLimits.SNOOZE_LIMIT)

    val vibrate: Pref<Boolean> = booleanPref("default_vibrate", true)

    val volumeRampSeconds: Pref<Int> = intPref("default_volume_ramp_seconds", 15).clampedTo(ClockLimits.VOLUME_RAMP_SECONDS)

    val alarmRingtoneUri: Pref<String?> = nullableStringPref("default_alarm_ringtone_uri").blankAsAbsent()

    val timerRingtoneUri: Pref<String?> = nullableStringPref("default_timer_ringtone_uri").blankAsAbsent()

    val dismissChallenge: Pref<DismissChallenge> =
        enumPref("default_dismiss_challenge", DismissChallenge.NONE)

    /** Normalised through [Zones] both ways, so a zone the device dropped reads as absent. */
    val homeZoneId: Pref<String?> = nullableStringPref("home_zone_id")
        .map(decode = Zones::normalise, encode = Zones::normalise)

    /**
     * The world clock tab's readouts to the second, with a second hand on the
     * face (#23). Off by default: it is what makes the tab wake every second
     * rather than every minute. Not part of `ClockDefaults`, which alarms and
     * timers inherit from, so flipping it re-emits nothing they watch.
     */
    val worldClockSeconds: Pref<Boolean> = booleanPref("world_clock_show_seconds", false)

    private fun Pref<Int>.clampedTo(range: IntRange): Pref<Int> =
        map(decode = { it.coerceIn(range) }, encode = { it.coerceIn(range) })

    private fun Pref<String?>.blankAsAbsent(): Pref<String?> {
        val trim: (String?) -> String? = { it?.trim()?.takeIf(String::isNotEmpty) }
        return map(decode = trim, encode = trim)
    }
}
