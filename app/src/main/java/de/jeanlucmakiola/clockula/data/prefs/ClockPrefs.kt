package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.Zones
import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.booleanPref
import de.jeanlucmakiola.floret.prefs.enumPref
import de.jeanlucmakiola.floret.prefs.intPref
import de.jeanlucmakiola.floret.prefs.longPref
import de.jeanlucmakiola.floret.prefs.nullableStringPref
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The clock defaults' on-disk keys. Reads and writes both clamp through
 * [Pref.map], so a value the user could never choose — a hand-edited file, a
 * restored backup from a future version — cannot come back out of the store.
 */
object ClockPrefs {

    private val MIN_TIMER_DURATION = 1.seconds
    private val MAX_TIMER_DURATION = 24.hours

    val snoozeMinutes: Pref<Int> = intPref("default_snooze_minutes", 10).clampedTo(1..60)

    val snoozeLimit: Pref<Int> = intPref("default_snooze_limit", 3).clampedTo(0..10)

    val vibrate: Pref<Boolean> = booleanPref("default_vibrate", true)

    val volumeRampSeconds: Pref<Int> = intPref("default_volume_ramp_seconds", 15).clampedTo(0..60)

    val alarmRingtoneUri: Pref<String?> = nullableStringPref("default_alarm_ringtone_uri").blankAsAbsent()

    val timerRingtoneUri: Pref<String?> = nullableStringPref("default_timer_ringtone_uri").blankAsAbsent()

    val dismissChallenge: Pref<DismissChallenge> =
        enumPref("default_dismiss_challenge", DismissChallenge.NONE)

    val timerDurationMillis: Pref<Duration> = longPref(
        "default_timer_duration_millis",
        5.minutes.inWholeMilliseconds,
    ).map(
        decode = { it.milliseconds.coerceIn(MIN_TIMER_DURATION, MAX_TIMER_DURATION) },
        encode = { it.coerceIn(MIN_TIMER_DURATION, MAX_TIMER_DURATION).inWholeMilliseconds },
    )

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
