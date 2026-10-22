package de.jeanlucmakiola.clockula.domain.bedtime

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay

/**
 * The bedtime schedule (issue #1): an opt-in Do Not Disturb mode Clockula
 * turns on at [bedtime] and off at [wakeTime]. [days] are the nights the
 * mode *starts* on, so a Friday-only schedule runs from Friday evening into
 * Saturday morning.
 */
data class BedtimeSettings(
    val enabled: Boolean = false,
    val bedtime: TimeOfDay = TimeOfDay(22, 30),
    val wakeTime: TimeOfDay = TimeOfDay(7, 0),
    val days: RepeatDays = RepeatDays.EVERY_DAY,
    /** How long before [bedtime] to post a reminder; 0 is off. */
    val reminderMinutes: Int = 0,
    val effects: BedtimeEffects = BedtimeEffects(),
)

/**
 * The screen effects a mode can carry on Android 15 and later
 * (`ZenDeviceEffects`). Earlier versions keep the setting and ignore it.
 */
data class BedtimeEffects(
    val grayscale: Boolean = true,
    val dimWallpaper: Boolean = true,
    val darkTheme: Boolean = true,
    val hideAlwaysOnDisplay: Boolean = false,
)

object BedtimeLimits {
    /** The reminder lead times the picker offers, in minutes; 0 is off. */
    val REMINDER_CHOICES: List<Int> = listOf(0, 15, 30, 45, 60)

    /** Anything read from disk or a backup is clamped into this. */
    val REMINDER_MINUTES: IntRange = 0..120

    /**
     * The nights from a stored mask. The screen never lets the last night go,
     * so an empty mask (corrupt, or written around it) reads as every night,
     * on disk and in a backup alike.
     */
    fun nights(mask: Int): RepeatDays = RepeatDays.fromMask(mask).takeIf { it.isRepeating } ?: RepeatDays.EVERY_DAY
}
