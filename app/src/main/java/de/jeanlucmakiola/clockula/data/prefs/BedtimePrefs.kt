package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeLimits
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.booleanPref
import de.jeanlucmakiola.floret.prefs.intPref

/**
 * The bedtime schedule's on-disk keys (issue #1). Configuration only: the
 * id of the system mode Clockula created is not stored at all, because the
 * platform already lists an app's own rules (`AndroidBedtimeMode`), and a
 * stored id would go stale after a restore onto another device.
 */
object BedtimePrefs {

    private val DEFAULT = BedtimeSettings()

    val enabled: Pref<Boolean> = booleanPref("bedtime_enabled", DEFAULT.enabled)

    val bedtime: Pref<TimeOfDay> = intPref("bedtime_start_minutes", DEFAULT.bedtime.minutesOfDay).asTimeOfDay()

    val wakeTime: Pref<TimeOfDay> = intPref("bedtime_wake_minutes", DEFAULT.wakeTime.minutesOfDay).asTimeOfDay()

    /**
     * The 7-bit mask `RepeatDays` uses; a corrupt value cannot widen the set.
     * The screen never lets the last night go, so an empty mask (corrupt, or
     * written around it) reads as every night, as a backup's does.
     */
    val days: Pref<RepeatDays> = intPref("bedtime_days", DEFAULT.days.mask)
        .map(
            decode = BedtimeLimits::nights,
            encode = { it.mask },
        )

    val reminderMinutes: Pref<Int> = intPref("bedtime_reminder_minutes", DEFAULT.reminderMinutes)
        .map(
            decode = { it.coerceIn(BedtimeLimits.REMINDER_MINUTES) },
            encode = { it.coerceIn(BedtimeLimits.REMINDER_MINUTES) },
        )

    val grayscale: Pref<Boolean> = booleanPref("bedtime_effect_grayscale", DEFAULT.effects.grayscale)

    val dimWallpaper: Pref<Boolean> = booleanPref("bedtime_effect_dim_wallpaper", DEFAULT.effects.dimWallpaper)

    val darkTheme: Pref<Boolean> = booleanPref("bedtime_effect_dark_theme", DEFAULT.effects.darkTheme)

    val hideAlwaysOnDisplay: Pref<Boolean> =
        booleanPref("bedtime_effect_hide_aod", DEFAULT.effects.hideAlwaysOnDisplay)

    /**
     * Whether Clockula last switched the mode on or off: device state, not
     * configuration, so it is not in the JSON backup. It lets a pass switch
     * the mode only when the schedule crossed a boundary since, and leave a
     * mode the user switched by hand alone otherwise.
     */
    val appliedActive: Pref<Boolean> = booleanPref("bedtime_applied_active", false)

    /** A rule rewrite the system refused, still owed; device state like the above. */
    val ruleStale: Pref<Boolean> = booleanPref("bedtime_rule_stale", false)

    /** A state change the system refused, still owed; device state like the above. */
    val stateOwed: Pref<Boolean> = booleanPref("bedtime_state_owed", false)

    /** Minutes since midnight on disk, clamped into a day both ways. */
    private fun Pref<Int>.asTimeOfDay(): Pref<TimeOfDay> = map(
        decode = { minutes ->
            val clamped = minutes.coerceIn(0, MINUTES_PER_DAY - 1)
            TimeOfDay(clamped / 60, clamped % 60)
        },
        encode = { it.minutesOfDay },
    )

    private const val MINUTES_PER_DAY = 24 * 60
}
