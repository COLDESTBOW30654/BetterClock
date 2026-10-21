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

    /**
     * Null — absent, or not a boolean — means "never settled", and reads as
     * [vibrate]: what every timer vibrated by before the setting existed (#22).
     * `SettingsPrefs.settleTimerVibrate` writes it once at startup, off on a
     * fresh install. Stored as text because the kit has no nullable boolean.
     */
    val timerVibrate: Pref<Boolean?> = nullableStringPref("default_timer_vibrate").map(
        decode = { it?.toBooleanStrictOrNull() },
        encode = { it?.toString() },
    )

    val timerVolumeRampSeconds: Pref<Int> =
        intPref("default_timer_volume_ramp_seconds", 0).clampedTo(ClockLimits.VOLUME_RAMP_SECONDS)

    val dismissChallenge: Pref<DismissChallenge> =
        enumPref("default_dismiss_challenge", DismissChallenge.NONE)

    /** Normalised through [Zones] both ways, so a zone the device dropped reads as absent. */
    val homeZoneId: Pref<String?> = nullableStringPref("home_zone_id")
        .map(decode = Zones::normalise, encode = Zones::normalise)

    private fun Pref<Int>.clampedTo(range: IntRange): Pref<Int> =
        map(decode = { it.coerceIn(range) }, encode = { it.coerceIn(range) })

    private fun Pref<String?>.blankAsAbsent(): Pref<String?> {
        val trim: (String?) -> String? = { it?.trim()?.takeIf(String::isNotEmpty) }
        return map(decode = trim, encode = trim)
    }
}
